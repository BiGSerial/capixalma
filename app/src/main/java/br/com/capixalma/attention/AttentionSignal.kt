package br.com.capixalma.attention

/**
 * Chamada sonora local de atenção. Não é serviço de emergência e não tem alcance
 * garantido: depende do volume e do ambiente.
 */
interface AttentionSignal {
    fun start()

    fun stop()

    /** Volume do canal de alarme zerado: a chamada não seria ouvida. */
    fun isMuted(): Boolean
}
