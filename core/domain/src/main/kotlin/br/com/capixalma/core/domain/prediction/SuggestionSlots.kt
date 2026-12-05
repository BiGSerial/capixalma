package br.com.capixalma.core.domain.prediction

/**
 * Distribui sugestões em posições fixas da tela (ADR 0008).
 *
 * - O número de posições é fixo (configuração do usuário), então os alvos não mudam de lugar
 *   nem de tamanho entre atualizações.
 * - Uma sugestão que continua presente na nova lista permanece na mesma posição, para quem
 *   aprendeu onde ela fica (toque, varredura ou olhar).
 * - As demais posições recebem os novos candidatos por ordem de pontuação.
 * - Posições sem candidato ficam vazias (null), em vez de puxar os outros alvos.
 */
public object SuggestionSlots {
    public fun assign(previous: List<String?>, ranked: List<Suggestion>, slotCount: Int): List<Suggestion?> {
        require(slotCount > 0) { "slotCount must be positive" }
        val candidates = ranked.distinctBy { it.id }.take(slotCount)
        val byId = candidates.associateBy { it.id }
        val slots = arrayOfNulls<Suggestion>(slotCount)
        val placed = HashSet<String>()
        previous.take(slotCount).forEachIndexed { index, id ->
            val kept = id?.let(byId::get)
            if (kept != null) {
                slots[index] = kept
                placed += kept.id
            }
        }
        val remaining = candidates.filter { it.id !in placed }.iterator()
        for (index in slots.indices) {
            if (slots[index] == null && remaining.hasNext()) slots[index] = remaining.next()
        }
        return slots.toList()
    }

    /** Identificador estável do alvo para adaptadores de entrada (toque, switch, olhar). */
    public fun targetId(index: Int): String = "$TARGET_PREFIX$index"

    public fun indexOf(targetId: String): Int? = targetId.removePrefix(TARGET_PREFIX).takeIf { targetId.startsWith(TARGET_PREFIX) }?.toIntOrNull()

    public const val TARGET_PREFIX: String = "prediction.slot."
}
