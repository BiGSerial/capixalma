package br.com.capixalma.usage

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro LOCAL de toques para aperfeiçoar o protótipo de frases (ADR 0009): quantos toques
 * cada mensagem custou, de que tipo, em que posição da grade e com que intervalo. Coleta só o
 * que serve para reduzir toques; nenhum texto (escrito, sugerido ou falado), nenhum horário
 * absoluto, nenhum identificador. Nada é transmitido: o arquivo fica na pasta do app e é lido
 * pelo mantenedor via adb (ml/device/pull_usage.sh, ml/scripts/analyze_usage.py).
 */
interface UsageRecorder {
    /**
     * Um toque que mudou o rascunho. [slot]: posição na grade (-1 fora dela); [words]: palavras
     * inseridas pela sugestão; [phrasesVisible]: frases do modelo visíveis no momento do toque.
     */
    fun onTap(kind: TapKind, slot: Int = -1, words: Int = 0, phrasesVisible: Int = 0)
    fun onSpoken(chars: Int, words: Int)
    fun onClear()
    fun onQuickSpeak()
}

enum class TapKind(val code: String) {
    WORD("L"), PHRASE("N"), KEY("T"), DELETE("A"), UNDO("D"), PUNCTUATION("P"),
}

/**
 * Uma sessão por arquivo (`toques-<data>-<n>.json`), reescrito a cada mensagem falada ou apagada.
 * Cada toque vira `[tipo, posição, palavras, frases_visíveis, décimos_de_segundo_desde_o_anterior]`.
 */
class FileUsageRecorder(
    private val dir: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val write: (File, String) -> Unit = { file, text -> file.writeText(text) },
) : UsageRecorder {
    private class Message(val taps: MutableList<String> = mutableListOf(), var chars: Int = 0, var words: Int = 0, var tenths: Long = 0)

    private val file = File(dir, "toques-${SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(Date(clock()))}-${clock() % 100_000}.json")
    private val spoken = mutableListOf<Message>()
    private var current = Message()
    private var firstTapAt = 0L
    private var lastTapAt = 0L
    private var cleared = 0
    private var clearedTaps = 0
    private var quickSpeaks = 0

    @Synchronized override fun onTap(kind: TapKind, slot: Int, words: Int, phrasesVisible: Int) {
        val now = clock()
        val gap = if (current.taps.isEmpty()) 0 else (now - lastTapAt + 50) / 100
        if (current.taps.isEmpty()) firstTapAt = now
        lastTapAt = now
        current.taps += "[\"${kind.code}\",$slot,$words,$phrasesVisible,${minOf(gap, MAX_GAP_TENTHS)}]"
    }

    @Synchronized override fun onSpoken(chars: Int, words: Int) {
        current.chars = chars
        current.words = words
        current.tenths = if (current.taps.isEmpty()) 0 else (clock() - firstTapAt + 50) / 100
        spoken += current
        current = Message()
        save()
    }

    /** Mensagem abandonada: guarda só quantos toques foram perdidos. */
    @Synchronized override fun onClear() {
        // Limpar o que já foi falado não é abandono.
        if (current.taps.isEmpty()) return
        cleared++
        clearedTaps += current.taps.size
        current = Message()
        save()
    }

    @Synchronized override fun onQuickSpeak() { quickSpeaks++; save() }

    @Synchronized fun toJson(): String = buildString {
        val taps = spoken.sumOf { it.taps.size }
        val chars = spoken.sumOf { it.chars }
        append("{\"versao\":2")
        append(",\"mensagens_faladas\":").append(spoken.size)
        append(",\"toques\":").append(taps)
        append(",\"caracteres\":").append(chars)
        append(",\"economia_vs_teclado\":").append(String.format(Locale.ROOT, "%.3f", if (chars > 0) 1.0 - taps.toDouble() / chars else 0.0))
        append(",\"mensagens_apagadas\":").append(cleared)
        append(",\"toques_perdidos\":").append(clearedTaps)
        append(",\"falas_rapidas\":").append(quickSpeaks)
        append(",\"mensagens\":[")
        spoken.forEachIndexed { i, m ->
            if (i > 0) append(',')
            append("{\"caracteres\":${m.chars},\"palavras\":${m.words},\"decimos\":${m.tenths},\"toques\":[")
            append(m.taps.joinToString(","))
            append("]}")
        }
        append("]}")
    }

    private fun save() {
        runCatching {
            dir.mkdirs()
            write(file, toJson())
        }
    }

    private companion object {
        /** Pausas acima de 5 min contam como 5 min (a pessoa saiu da conversa). */
        const val MAX_GAP_TENTHS = 3_000L
    }
}
