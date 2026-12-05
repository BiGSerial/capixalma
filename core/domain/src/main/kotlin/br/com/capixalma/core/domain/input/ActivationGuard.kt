package br.com.capixalma.core.domain.input

/**
 * Proteção contra acionamento acidental, independente do meio (toque, switch, olhar).
 *
 * - Repetição: o mesmo alvo acionado de novo em menos de [repeatWindowMillis] é ignorado
 *   (tremor, toque duplo involuntário, dwell que dispara duas vezes).
 * - Alvos protegidos (ex.: "Apagar tudo") são ignorados se outro alvo foi acionado há menos
 *   de [protectedWindowMillis]: evita que o dedo ou o olhar "escorregue" de uma sugestão
 *   para uma ação destrutiva. Desfazer continua disponível em qualquer caso.
 */
public class ActivationGuard(
    private val repeatWindowMillis: Long = 250,
    private val protectedWindowMillis: Long = 700,
    private val clock: () -> Long,
) {
    private var lastTarget: String? = null
    private var lastAt: Long = Long.MIN_VALUE / 2

    public fun accept(targetId: String, protected: Boolean = false): Boolean {
        val now = clock()
        val elapsed = now - lastAt
        val rejected = (targetId == lastTarget && elapsed < repeatWindowMillis) ||
            (protected && targetId != lastTarget && elapsed < protectedWindowMillis)
        if (!rejected) {
            lastTarget = targetId
            lastAt = now
        }
        return !rejected
    }
}
