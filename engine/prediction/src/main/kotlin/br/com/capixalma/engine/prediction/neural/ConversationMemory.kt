package br.com.capixalma.engine.prediction.neural

/**
 * Memória local das mensagens que a pessoa FALOU (aprendizado opt-in, ADR 0008/0009), usada
 * como contexto do modelo de linguagem: ele passa a continuar no jeito, nos assuntos e com os
 * nomes da própria pessoa. Nunca guarda sugestões não faladas; [clear] apaga tudo.
 *
 * O prompt é montado em ordem cronológica e cresce por acréscimo: o início não muda entre
 * mensagens, então o cache de prefixo do motor continua válido. Quando passa de
 * [maxPromptChars], a janela descarta as mais antigas até a metade (um recálculo só).
 */
public class ConversationMemory(
    private val maxStored: Int = 20,
    private val maxPromptChars: Int = 400,
    private val maxMessageChars: Int = 160,
) {
    private val messages = ArrayDeque<String>()
    private var windowStart = 0

    public val size: Int get() = messages.size

    /** Mensagens atuais (para persistir). */
    public fun snapshot(): List<String> = messages.toList()

    public fun restore(saved: List<String>) {
        messages.clear()
        saved.mapNotNull(::clean).takeLast(maxStored).forEach(messages::addLast)
        windowStart = 0
        shrinkWindow(maxPromptChars)
    }

    public fun add(text: String) {
        val message = clean(text) ?: return
        if (messages.lastOrNull() == message) return
        messages.addLast(message)
        while (messages.size > maxStored) {
            messages.removeFirst()
            windowStart = maxOf(0, windowStart - 1)
        }
        if (windowChars() > maxPromptChars) shrinkWindow(maxPromptChars / 2)
    }

    public fun clear() {
        messages.clear()
        windowStart = 0
    }

    /** Texto que a pessoa já falou, para o [NeuralContract] (nomes e números próprios). */
    public fun learnedText(): String = messages.joinToString(" ")

    /** Prompt: cabeçalho fixo, mensagens da janela e o rascunho (sem espaço final). */
    public fun prompt(draft: String): String = buildString {
        append(HEADER)
        for (i in windowStart until messages.size) append(LINE).append(messages[i]).append('\n')
        append(LINE).append(draft.trimEnd(' '))
    }

    private fun windowChars(): Int = (windowStart until messages.size).sumOf { messages[it].length + 1 }

    private fun shrinkWindow(limit: Int) {
        while (windowStart < messages.size && windowChars() > limit) windowStart++
    }

    private fun clean(text: String): String? =
        text.replace(Regex("\\s+"), " ").trim().take(maxMessageChars).takeIf { it.isNotEmpty() }

    public companion object {
        /** Mesmo prefixo do ajuste e do benchmark (ml/aacbench/engines.py: PREFIX). */
        public const val HEADER: String = "Mensagens curtas em português do Brasil, escritas por uma pessoa durante uma conversa do dia a dia.\n"
        public const val LINE: String = "Mensagem: "
    }
}
