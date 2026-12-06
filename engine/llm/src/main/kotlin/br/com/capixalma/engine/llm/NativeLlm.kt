package br.com.capixalma.engine.llm

/** Ponte JNI (src/main/cpp/capixalma_llm.cpp). Todas as chamadas na mesma thread, exceto [abort]. */
internal object NativeLlm {
    @JvmStatic external fun create(modelPath: String, threads: Int, contextTokens: Int, branches: Int): Long

    /** Ramos como UTF-8: "<F|C>\t<texto>\n" (F = terminou naturalmente, C = cortado). null = falha ou cancelado. */
    @JvmStatic external fun suggest(handle: Long, promptUtf8: ByteArray, maxTokens: Int, maxWords: Int): ByteArray?

    /** Pode ser chamado de qualquer thread: interrompe o cálculo em andamento. */
    @JvmStatic external fun abort(handle: Long)

    @JvmStatic external fun release(handle: Long)
}
