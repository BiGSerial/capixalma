package br.com.capixalma.core.domain.prediction

import br.com.capixalma.core.domain.TextRange
import kotlinx.coroutines.flow.StateFlow

/**
 * Motor de predição. Implementações: regras + léxico + n-gramas locais
 * (`:engine:prediction`); inferência local futura (IA) entra como outra implementação
 * ou como fonte adicional de um motor composto (ADR 0008).
 *
 * Contrato:
 * - independente de UI e de voz: nunca fala, nunca edita; só propõe;
 * - cancelável: o chamador cancela pedidos obsoletos e descarta resultados de revisões antigas;
 * - determinístico para a mesma entrada e o mesmo estado de aprendizado;
 * - não registra o texto em logs.
 */
public interface PredictionEngine {
    public suspend fun suggest(request: PredictionRequest): List<Suggestion>
}

/**
 * Motor opcional que ocupa recursos pesados (ex.: modelo de linguagem local) e os libera sob
 * pressão de memória. Volta a carregar sozinho no próximo pedido.
 */
public interface ReleasablePredictionEngine : PredictionEngine {
    public fun release()
}

/**
 * O que um motor lento (ex.: modelo local) está fazendo, para a interface mostrar um contador.
 * Só contagens e duração; nunca texto.
 */
public data class EngineActivity(
    val running: Boolean = false,
    /** Tokens do contexto a calcular nesta chamada (o resto veio do cache) e quantos já foram. */
    val contextTokens: Int = 0,
    val contextDone: Int = 0,
    /** Tokens gerados nesta chamada (todos os ramos). */
    val generatedTokens: Int = 0,
    /** Duração da chamada (ao vivo enquanto roda; final depois). */
    val millis: Long = 0,
    /** A última chamada foi interrompida (a pessoa continuou escrevendo). */
    val interrupted: Boolean = false,
    /** Já houve alguma chamada desde que o app abriu. */
    val started: Boolean = false,
) {
    val totalTokens: Int get() = contextDone + generatedTokens
}

/** Motor que expõe a própria atividade (ver [EngineActivity]). */
public interface ObservableEngine {
    public val activity: StateFlow<EngineActivity>
}

/**
 * Snapshot do rascunho no momento do pedido. Só contém texto que o usuário
 * autorizou como contexto; nenhum histórico é enviado implicitamente.
 */
public data class PredictionRequest(
    /** Etiqueta BCP 47, por exemplo "pt-BR". */
    val languageTag: String,
    val text: String,
    val revision: Long,
    /** Posição do cursor em [text]; o prefixo em edição termina aqui. */
    val cursor: Int,
    val limit: Int,
    val context: PredictionContext = PredictionContext(),
) {
    init {
        require(languageTag.isNotBlank()) { "languageTag must not be blank" }
        require(cursor in 0..text.length) { "cursor out of bounds" }
        require(limit > 0) { "limit must be positive" }
    }

    override fun toString(): String = "PredictionRequest(languageTag=$languageTag, length=${text.length}, revision=$revision, cursor=$cursor, limit=$limit)"
}

/** Gênero gramatical de quem fala, usado só para ordenar formas como "cansado/cansada". */
public enum class SpeakerGender { UNSPECIFIED, FEMININE, MASCULINE }

/**
 * Contexto opcional e explícito. Campos novos (assunto, horário, IA semântica) entram
 * aqui em fases futuras, sempre por autorização do usuário.
 */
public data class PredictionContext(
    val speakerGender: SpeakerGender = SpeakerGender.UNSPECIFIED,
    /** Maiúscula no início de frase, conforme a preferência do teclado. */
    val capitalizeSentenceStart: Boolean = true,
    /** Usa o aprendizado pessoal local (quando habilitado pelo usuário). */
    val usePersonal: Boolean = false,
    /**
     * Quantas posições, no começo da lista, são só de conectivos ("de", "do", "um", "com"…),
     * escolhidos conforme a frase. 0 = sem linha de conectivos. Ids começam com [CONNECTOR_PREFIX].
     */
    val connectorSlots: Int = 0,
) {
    public companion object {
        public const val CONNECTOR_PREFIX: String = "k:"
    }
}

public data class Suggestion(
    /** Identificador estável: o mesmo candidato recebe o mesmo id em revisões seguidas. */
    val id: String,
    /** Trecho do rascunho que a sugestão substitui (vazio = inserção no cursor). */
    val replacementRange: TextRange,
    val text: String,
    val source: SuggestionSource,
    val score: Double,
    /** Revisão do rascunho para a qual a sugestão foi calculada. */
    val revision: Long,
    val kind: SuggestionKind = SuggestionKind.WORD,
) {
    /** Sem o texto: sugestões derivam do que o usuário escreveu e não devem vazar em logs. */
    override fun toString(): String = "Suggestion(id-hash=${id.hashCode()}, kind=$kind, source=$source, revision=$revision)"
}

public enum class SuggestionSource { LEXICON, RULES, STATISTICAL, PHRASE, PERSONAL, NEURAL, FALLBACK }

public enum class SuggestionKind {
    WORD,
    PRONOUN,
    VERB,
    ARTICLE,
    PREPOSITION,
    CONTRACTION,
    NOUN,
    ADJECTIVE,
    EXPRESSION,
    PHRASE,
    PUNCTUATION,
    ;

    public val isPunctuation: Boolean get() = this == PUNCTUATION
}

/**
 * Aprendizado pessoal local e opcional (ADR 0008). Recebe somente texto que o usuário
 * confirmou explicitamente (fala do rascunho). Nada é transmitido.
 */
public interface LanguageLearner {
    /** Registra uma expressão confirmada. Sem efeito quando o aprendizado está desligado. */
    public suspend fun learn(text: String)

    /** Apaga todo o histórico aprendido (memória e armazenamento). */
    public suspend fun forget()

    /** Quantidade de sequências aprendidas (para exibir nos ajustes). */
    public suspend fun size(): Int
}

/** Persistência do aprendizado pessoal: sequências de até 3 palavras com frequência e recência. */
public interface LearningRepository {
    public suspend fun load(): List<LearnedSequence>

    public suspend fun record(sequences: List<SequenceKey>, nowMillis: Long)

    public suspend fun clear()
}

/** [context] são até duas palavras anteriores separadas por espaço ("" = início de frase). */
public data class SequenceKey(val context: String, val next: String) {
    override fun toString(): String = "SequenceKey(…)"
}

public data class LearnedSequence(val key: SequenceKey, val count: Int, val lastUsedMillis: Long)
