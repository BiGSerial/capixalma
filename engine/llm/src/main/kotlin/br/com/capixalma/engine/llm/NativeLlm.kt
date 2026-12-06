package br.com.capixalma.engine.llm

/** Ponte JNI (src/main/cpp/capixalma_llm.cpp). Todas as chamadas na mesma thread, exceto [abort]. */
internal object NativeLlm {
    @JvmStatic external fun create(modelPath: String, threads: Int, contextTokens: Int, branches: Int): Long

    /** Ramos como UTF-8: "<F|C>\t<texto>\n" (F = terminou naturalmente, C = cortado). null = falha ou cancelado. */
    @JvmStatic external fun suggest(handle: Long, promptUtf8: ByteArray, maxTokens: Int, maxWords: Int): ByteArray?

    /** Pode ser chamado de qualquer thread: interrompe o cálculo em andamento. */
    @JvmStatic external fun abort(handle: Long)

    /**
     * Progresso da chamada em andamento (qualquer thread): bit 48 = rodando; bits 32–47 = tokens
     * do contexto a calcular; 16–31 = já calculados; 0–15 = tokens gerados. Só contagens.
     */
    @JvmStatic external fun progress(handle: Long): Long

    @JvmStatic external fun release(handle: Long)
}
