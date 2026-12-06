package br.com.capixalma.engine.llm

import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import br.com.capixalma.core.domain.prediction.EngineActivity
import br.com.capixalma.core.domain.prediction.LanguageLearner
import br.com.capixalma.core.domain.prediction.ObservableEngine
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.core.domain.prediction.ReleasablePredictionEngine
import br.com.capixalma.core.domain.prediction.Suggestion
import br.com.capixalma.engine.prediction.neural.ConversationMemory
import br.com.capixalma.engine.prediction.Vocabulary
import br.com.capixalma.engine.prediction.neural.NeuralContinuations
import br.com.capixalma.engine.prediction.neural.SpellingRepair
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Frases sugeridas por modelo de linguagem local (experimental, offline). Só existe se o
 * arquivo do modelo foi copiado para o aparelho ([modelFile]); o APK não traz modelo.
 *
 * - carrega sob demanda, com mmap: os pesos ficam como páginas de arquivo, descartáveis pelo sistema;
 * - uma chamada por vez numa thread própria; cancelar a corrotina interrompe o cálculo nativo;
 * - toda continuação passa pelo filtro de contrato ([NeuralContinuations]) antes de virar sugestão;
 * - aprende (só com o aprendizado pessoal ligado) com as mensagens que a pessoa FALOU: elas
 *   entram como contexto do modelo ([ConversationMemory]), guardadas em arquivo privado do app;
 *   "Esquecer" apaga tudo;
 * - nunca registra texto em log: só durações e contagens;
 * - expõe o progresso de cada cálculo ([activity]: tokens do contexto e gerados), para a tela.
 */
public class LlmPrediction private constructor(
    private val modelFile: File,
    /** Cópia entregue via adb na pasta externa do app; movida para [modelFile] no primeiro uso. */
    private val incoming: File,
    private val threads: Int,
    /** Mensagens faladas (aprendizado opt-in); arquivo privado, fora de backup. */
    private val memoryFile: File,
) : ReleasablePredictionEngine, LanguageLearner, ObservableEngine {
    private val memory = ConversationMemory()
    private val memoryLock = Any()

    private val executorInstance = Executors.newSingleThreadExecutor { runnable ->
        Thread({
            Process.setThreadPriority(LLM_THREAD_PRIORITY)
            runnable.run()
        }, "capixalma-llm").apply { isDaemon = true }
    }

    private fun executor() = executorInstance

    private val _activity = MutableStateFlow(EngineActivity())
    override val activity: StateFlow<EngineActivity> = _activity.asStateFlow()

    /** Lê o progresso nativo enquanto um cálculo roda (só contagens). */
    private val ticker = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "capixalma-llm-progress").apply { isDaemon = true }
    }
    private val progressLock = Any()

    /**
     * Roda uma chamada nativa publicando o progresso a cada [PROGRESS_MS]. O handle só é liberado
     * nesta mesma thread, depois daqui; o lock garante que nenhuma leitura fica para trás.
     */
    private fun tracked(call: (Long) -> ByteArray?): ByteArray? {
        val h = handle
        if (h == 0L) return null
        val started = System.nanoTime()
        var live = true
        val task = ticker.scheduleWithFixedDelay({
            synchronized(progressLock) { if (live) publish(NativeLlm.progress(h), started, interrupted = false) }
        }, 0, PROGRESS_MS, TimeUnit.MILLISECONDS)
        val result = try {
            call(h)
        } finally {
            synchronized(progressLock) { live = false }
            task.cancel(false)
        }
        publish(NativeLlm.progress(h) and RUNNING_BIT.inv(), started, interrupted = result == null)
        return result
    }

    private fun publish(packed: Long, started: Long, interrupted: Boolean) {
        _activity.value = EngineActivity(
            running = packed and RUNNING_BIT != 0L,
            contextTokens = ((packed ushr 32) and 0xFFFF).toInt(),
            contextDone = ((packed ushr 16) and 0xFFFF).toInt(),
            generatedTokens = (packed and 0xFFFF).toInt(),
            millis = (System.nanoTime() - started) / 1_000_000,
            interrupted = interrupted,
            started = true,
        )
    }

    init {
        // Depois do executor: a ordem de inicialização em Kotlin segue a declaração.
        executor().execute {
            restoreMemory()
            prewarm()
        }
    }

    /**
     * Com memória aprendida, o contexto tem ~100+ tokens: calculá-lo na primeira sugestão custava
     * ~5 s no SM-P619. Aqui ele é calculado ao abrir o app (thread de baixa prioridade) e fica no
     * cache de prefixo; a primeira sugestão real já parte dele.
     */
    private fun prewarm() {
        val prompt = synchronized(memoryLock) { if (memory.size == 0) null else memory.prompt("") } ?: return
        val started = System.nanoTime()
        runCatching {
            if (handle == 0L) load()
            tracked { h -> NativeLlm.suggest(h, prompt.toByteArray(Charsets.UTF_8), 1, 1) }
        }
        Log.i("CapixalmaPerf", "llm_prewarm=${(System.nanoTime() - started) / 1_000_000}ms")
    }

    @Volatile private var handle = 0L

    override suspend fun suggest(request: PredictionRequest): List<Suggestion> {
        val draft = request.text.substring(0, request.cursor)
        // O modelo vê o rascunho com a grafia corrigida (o texto da pessoa não muda).
        val context = SpellingRepair.forPrompt(draft, Vocabulary.default)
        var learned = ""
        val raw: ByteArray = suspendCancellableCoroutine { cont ->
            executor().execute {
                // Pedido cancelado enquanto esperava na fila (a pessoa já digitou outra letra): nem começa.
                if (!cont.isActive) return@execute
                // Prompt montado aqui, na vez do pedido: já inclui a memória carregada, e o cache de
                // prefixo preparado por [prewarm] continua válido.
                val prompt = synchronized(memoryLock) {
                    learned = memory.learnedText()
                    memory.prompt(context)
                }
                val started = System.nanoTime()
                val result: ByteArray = runCatching {
                    if (handle == 0L) load()
                    tracked { h -> NativeLlm.suggest(h, prompt.toByteArray(Charsets.UTF_8), MAX_TOKENS, MAX_WORDS) }
                }.getOrNull() ?: EMPTY
                logStats(result, (System.nanoTime() - started) / 1_000_000)
                if (cont.isActive) cont.resume(result)
            }
            cont.invokeOnCancellation { handle.takeIf { it != 0L }?.let(NativeLlm::abort) }
        }
        if (raw.isEmpty()) return emptyList()
        val branches = String(raw, Charsets.UTF_8).lineSequence().mapNotNull { line ->
            val tab = line.indexOf('\t')
            // Linha "S	…" traz só contagens; ramos começam com F (terminou) ou C (cortado).
            if (tab != 1 || line[0] !in "FC" || REPLACEMENT_CHAR in line) null else NeuralContinuations.Branch(line.substring(2), line[0] == 'F')
        }.toList()
        return NeuralContinuations.toSuggestions(request, branches, MAX_WORDS, learned = learned, isWord = Vocabulary.default::isWord)
    }

    // ---- Aprendizado (só é chamado com o aprendizado pessoal ligado; ver CommunicationViewModel) ----

    override suspend fun learn(text: String) {
        // Erro de digitação não entra na memória (acento esquecido é corrigido).
        val clean = SpellingRepair.forMemory(text, Vocabulary.default) ?: return
        val saved = synchronized(memoryLock) {
            memory.add(clean)
            memory.snapshot()
        }
        executor().execute { persist(saved) }
    }

    override suspend fun forget() {
        synchronized(memoryLock) { memory.clear() }
        executor().execute { memoryFile.delete() }
    }

    override suspend fun size(): Int = synchronized(memoryLock) { memory.size }

    private fun restoreMemory() {
        val raw = runCatching { memoryFile.takeIf { it.isFile }?.readLines(Charsets.UTF_8) }.getOrNull().orEmpty()
        // Mensagens guardadas antes do filtro de grafia também passam por ele.
        val saved = raw.mapNotNull { SpellingRepair.forMemory(it, Vocabulary.default) }
        synchronized(memoryLock) { memory.restore(saved) }
        if (saved.size != raw.size) persist(synchronized(memoryLock) { memory.snapshot() })
        Log.i("CapixalmaPerf", "llm_memory_messages=${saved.size} dropped=${raw.size - saved.size}")
    }

    private fun persist(messages: List<String>) {
        runCatching {
            memoryFile.parentFile?.mkdirs()
            val tmp = File(memoryFile.path + ".tmp")
            tmp.writeText(messages.joinToString("\n"), Charsets.UTF_8)
            tmp.renameTo(memoryFile)
        }
    }

    /** Só contagens e tempo (nunca texto). */
    private fun logStats(raw: ByteArray, millis: Long) {
        if (raw.isEmpty()) {
            Log.i("CapixalmaPerf", "llm_native=${millis}ms cancelled_or_failed=1")
            return
        }
        val stats = String(raw, 0, minOf(raw.size, 64), Charsets.UTF_8).substringBefore('\n').split('\t')
        if (stats.size == 4 && stats[0] == "S") {
            Log.i("CapixalmaPerf", "llm_native=${millis}ms new_tokens=${stats[1]} prompt_tokens=${stats[2]} generated_tokens=${stats[3]}")
        }
    }

    private fun load() {
        val started = System.nanoTime()
        if (incoming.isFile) {
            modelFile.parentFile?.mkdirs()
            val tmp = File(modelFile.path + ".tmp")
            incoming.inputStream().use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 20) } }
            if (tmp.renameTo(modelFile)) incoming.delete()
            Log.i("CapixalmaPerf", "llm_model_installed=${(System.nanoTime() - started) / 1_000_000}ms")
        }
        handle = NativeLlm.create(modelFile.absolutePath, threads, CONTEXT_TOKENS, BRANCHES)
        Log.i("CapixalmaPerf", "llm_load=${(System.nanoTime() - started) / 1_000_000}ms ok=${handle != 0L} threads=$threads")
    }

    override fun release() {
        val current = handle
        if (current != 0L) NativeLlm.abort(current)
        executor().execute {
            if (handle != 0L) {
                NativeLlm.release(handle)
                handle = 0L
                Log.i("CapixalmaPerf", "llm_released=1")
            }
        }
    }

    public companion object {
        private val EMPTY = ByteArray(0)
        private const val REPLACEMENT_CHAR = '\uFFFD'
        // Um pouco abaixo do normal: não disputa com a interface, mas não vai para os núcleos lentos.
        private const val LLM_THREAD_PRIORITY = Process.THREAD_PRIORITY_LESS_FAVORABLE
        // Medido no SM-P619 dentro do app: 2→p50 1179 ms, 3→1123, 4→1045, 6→964, 8→1290.
        private const val THREADS = 6
        private const val CONTEXT_TOKENS = 512
        private const val BRANCHES = 6
        private const val MAX_TOKENS = 8
        private const val MAX_WORDS = 4
        private const val PROGRESS_MS = 100L
        private const val RUNNING_BIT = 1L shl 48

        /** Modelo instalado (armazenamento interno, fora de backup). */
        public fun modelFile(context: Context): File = File(context.noBackupFilesDir, "llm/model.gguf")

        /** Pasta que o adb alcança: model.gguf novo e o interruptor "desligado" (ml/device/install_llm_model.sh). */
        public fun dropDir(context: Context): File? = context.getExternalFilesDir("llm")

        /**
         * Cria o motor se o modelo existir e a CPU suportar dotprod (requisito da biblioteca
         * nativa); caso contrário devolve null e o app segue só com o motor lexical.
         * Chamado por reflexão pelo AppContainer.
         */
        @JvmStatic
        public fun create(context: Context): LlmPrediction? {
            val file = modelFile(context)
            val drop = dropDir(context)
            val incoming = File(drop, "model.gguf")
            if (File(drop, "desligado").exists()) {
                Log.i("CapixalmaPerf", "llm_disabled_by_switch=1")
                return null
            }
            if (!file.isFile && !incoming.isFile) return null
            if ("arm64-v8a" !in Build.SUPPORTED_ABIS || !cpuHasDotProd()) {
                Log.w("CapixalmaPerf", "llm_unsupported_cpu=1")
                return null
            }
            return try {
                System.loadLibrary("capixalma_llm")
                // Ajuste opcional para medição: arquivo "threads" (1–8) na mesma pasta do adb.
                val threads = File(drop, "threads").takeIf { it.isFile }?.readText()?.trim()?.toIntOrNull()?.coerceIn(1, 8) ?: THREADS
                LlmPrediction(file, incoming, threads, File(context.noBackupFilesDir, "llm/memoria.txt"))
            } catch (_: UnsatisfiedLinkError) {
                Log.w("CapixalmaPerf", "llm_library_missing=1")
                null
            }
        }

        private fun cpuHasDotProd(): Boolean = runCatching {
            File("/proc/cpuinfo").readLines().any { it.startsWith("Features") && " asimddp" in it }
        }.getOrDefault(false)
    }
}
