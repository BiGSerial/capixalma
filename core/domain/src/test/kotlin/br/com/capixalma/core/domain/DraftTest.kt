package br.com.capixalma.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DraftTest {
    @Test
    fun `aplica substituição e incrementa revisão`() {
        val draft = Draft(text = "quero agu", revision = 3)

        val result = draft.replace(TextRange(6, 9), "água", expectedRevision = 3)

        assertEquals(EditResult.Applied(Draft("quero água", revision = 4)), result)
    }

    @Test
    fun `insere em intervalo vazio`() {
        val result = Draft("oi").replace(TextRange(2, 2), " tudo bem", expectedRevision = 0)

        assertEquals(EditResult.Applied(Draft("oi tudo bem", revision = 1)), result)
    }

    @Test
    fun `rejeita revisão obsoleta sem alterar texto`() {
        val result = Draft("abc", revision = 2).replace(TextRange(0, 1), "x", expectedRevision = 1)

        assertEquals(EditResult.Rejected(EditResult.Reason.STALE_REVISION), result)
    }

    @Test
    fun `rejeita intervalo além do texto`() {
        val result = Draft("abc").replace(TextRange(1, 4), "x", expectedRevision = 0)

        assertEquals(EditResult.Rejected(EditResult.Reason.OUT_OF_BOUNDS), result)
    }

    @Test
    fun `valida invariantes`() {
        assertFailsWith<IllegalArgumentException> { Draft(revision = -1) }
        assertFailsWith<IllegalArgumentException> { TextRange(-1, 0) }
        assertFailsWith<IllegalArgumentException> { TextRange(2, 1) }
    }
}
