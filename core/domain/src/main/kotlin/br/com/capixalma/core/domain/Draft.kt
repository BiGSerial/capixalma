package br.com.capixalma.core.domain

import br.com.capixalma.core.domain.prediction.Suggestion

/**
 * Rascunho em composição. Cada edição aceita incrementa [revision], permitindo
 * descartar sugestões calculadas sobre um texto que já mudou (docs/architecture.md).
 */
public data class Draft(
    val text: String = "",
    val revision: Long = 0,
) {
    init {
        require(revision >= 0) { "revision must be non-negative" }
    }

    /**
     * Substitui `text[range.start, range.endExclusive)` por [replacement] somente se
     * [expectedRevision] corresponder à revisão atual e o intervalo for válido.
     */
    public fun replace(range: TextRange, replacement: String, expectedRevision: Long): EditResult = when {
        expectedRevision != revision -> EditResult.Rejected(EditResult.Reason.STALE_REVISION)
        range.endExclusive > text.length -> EditResult.Rejected(EditResult.Reason.OUT_OF_BOUNDS)
        else -> EditResult.Applied(
            Draft(
                text = text.replaceRange(range.start, range.endExclusive, replacement),
                revision = revision + 1,
            ),
        )
    }

    /** Aceita uma sugestão somente se ela foi calculada para a revisão atual. */
    public fun accept(suggestion: Suggestion): EditResult =
        replace(suggestion.replacementRange, suggestion.text, expectedRevision = suggestion.revision)
}

/** Intervalo semiaberto `[start, endExclusive)` sobre o texto do rascunho. */
public data class TextRange(val start: Int, val endExclusive: Int) {
    init {
        require(start >= 0) { "start must be non-negative" }
        require(endExclusive >= start) { "endExclusive must be >= start" }
    }
}

public sealed interface EditResult {
    public data class Applied(val draft: Draft) : EditResult

    public data class Rejected(val reason: Reason) : EditResult

    public enum class Reason { STALE_REVISION, OUT_OF_BOUNDS }
}
