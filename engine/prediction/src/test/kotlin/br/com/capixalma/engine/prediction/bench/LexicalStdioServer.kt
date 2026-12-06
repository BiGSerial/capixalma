package br.com.capixalma.engine.prediction.bench

import br.com.capixalma.core.domain.Draft
import br.com.capixalma.core.domain.editor.EditorState
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.engine.prediction.RulePredictionEngine
import kotlinx.coroutines.runBlocking

/**
 * Ponte de benchmark (ml/, não vai para o app): lê pedidos em stdin e responde em stdout,
 * aplicando cada sugestão exatamente como o app faria (EditorState.applySuggestion).
 *
 * Pedido: `<limite>\t<rascunho com \n escapado>`. Resposta (uma linha): itens separados por
 * TAB, cada um `tipo\u001Ftexto\u001Ftexto_resultante`. Linha vazia = sem sugestões.
 * Sem aprendizado pessoal; determinístico.
 */
fun main() {
    val engine = RulePredictionEngine().also { it.warmUp(); it.warmUpVocabulary() }
    var revision = 1L
    val out = System.out.bufferedWriter()
    System.`in`.bufferedReader().lineSequence().forEach { line ->
        val tab = line.indexOf('\t')
        val limit = line.substring(0, tab).toInt()
        val text = line.substring(tab + 1).replace("\\n", "\n")
        revision++
        val suggestions = runBlocking { engine.suggest(PredictionRequest("pt-BR", text, revision, text.length, limit)) }
        val editor = EditorState.restore(Draft(text, revision))
        val items = suggestions.mapNotNull { s ->
            val applied = editor.applySuggestion(
                s.replacementRange.start, s.replacementRange.endExclusive, s.text, s.kind.isPunctuation, revision,
            ) ?: return@mapNotNull null
            "${s.kind.name}\u001F${s.text}\u001F${applied.text.replace("\n", "\\n")}"
        }
        out.write(items.joinToString("\t"))
        out.newLine()
        out.flush()
    }
}
