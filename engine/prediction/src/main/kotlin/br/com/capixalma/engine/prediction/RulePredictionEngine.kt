package br.com.capixalma.engine.prediction

import br.com.capixalma.core.domain.TextRange
import br.com.capixalma.core.domain.prediction.PredictionContext
import br.com.capixalma.core.domain.prediction.PredictionEngine
import br.com.capixalma.core.domain.prediction.PredictionRequest
import br.com.capixalma.core.domain.prediction.SpeakerGender
import br.com.capixalma.core.domain.prediction.Suggestion
import br.com.capixalma.core.domain.prediction.SuggestionKind
import br.com.capixalma.core.domain.prediction.SuggestionSource
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.EnumMap
import kotlin.math.sqrt

/**
 * Motor determinístico e offline (ADR 0008): regras morfossintáticas + léxico versionado +
 * n-gramas do corpus-semente + aprendizado pessoal opcional. Sem rede, sem modelo neural.
 *
 * Saída: palavras/expressões ordenadas (até `limit`), seguidas das quatro pontuações
 * (`.`, `?`, `!`, `,`) com pontuação própria, para a interface destacar a mais provável.
 */
public class RulePredictionEngine internal constructor(
    private val resources: Lazy<Resources>,
    private val personal: PersonalModel?,
) : PredictionEngine {
    public constructor(personal: PersonalModel? = null) : this(lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Resources.load() }, personal)

    /** Carrega léxico e corpus (chamar fora da thread principal, de preferência na abertura). */
    public fun warmUp(): String = resources.value.lexicon.version

    /**
     * Carrega o vocabulário amplo (≈ 1 s no SM-P619). Separado de [warmUp] para as sugestões
     * básicas ficarem prontas antes; até lá o motor funciona só com o léxico.
     */
    public fun warmUpVocabulary(): String? = resources.value.loadVocabulary()?.version

    override suspend fun suggest(request: PredictionRequest): List<Suggestion> {
        if (!request.languageTag.equals(LANGUAGE, ignoreCase = true)) return emptyList()
        val res = resources.value
        currentCoroutineContext().ensureActive()
        val context = Text.analyze(request.text, request.cursor)
        val words = context.words
        val state = res.grammar.analyze(words)
        val sentenceStart = words.isEmpty()
        val capitalize = (sentenceStart && request.context.capitalizeSentenceStart) || context.prefix.firstOrNull()?.isUpperCase() == true
        val history = history(words)
        val prefix = Text.fold(context.prefix)
        val range = TextRange(context.prefixStart, request.cursor)
        val learner = personal?.takeIf { request.context.usePersonal && it.enabled }

        val scored = HashMap<String, Scored>()
        val lastWord = words.lastOrNull()
        fun offer(
            form: Form,
            gramWeight: Double,
            id: String = "w:${form.key}",
            replace: TextRange = range,
            ngramHistory: Pair<String, String> = history,
            previous: String? = lastWord,
        ) {
            if (prefix.isNotEmpty() && !form.folded.startsWith(prefix)) return
            // Gramática de junção: nada de "de da", "o um", "do de", "de o" (Junction).
            if (prefix.isEmpty() && !Junction.allows(previous, form.text.substringBefore(' '))) return
            if (state.lastWord != null && form.firstToken == state.lastWord && prefix.isEmpty()) return
            val ngram = chain(res.ngrams, ngramHistory, form)
            val mine = learner?.probability(ngramHistory.first, ngramHistory.second, form.firstToken) ?: 0.0
            var grammar = gramWeight
            if (prefix.isNotEmpty()) grammar = maxOf(grammar, PREFIX_FLOOR)
            if (grammar <= 0.0 && ngram < STAT_ONLY_MIN && mine <= 0.0) return
            val base = if (grammar > 0) grammar * (0.55 + 0.45 * form.weight) else 0.0
            val stat = NGRAM_WEIGHT * sqrt(ngram)
            val learned = PERSONAL_WEIGHT * sqrt(mine)
            val score = if (grammar > 0) base + stat + learned else STAT_ONLY_FACTOR * (stat + learned)
            val source = when {
                form.pos == Pos.PHRASE -> SuggestionSource.PHRASE
                learned > maxOf(base, stat) -> SuggestionSource.PERSONAL
                stat > base -> SuggestionSource.STATISTICAL
                else -> SuggestionSource.RULES
            }
            val text = if (capitalize && form.pos != Pos.PHRASE) Text.capitalize(form.text) else form.text
            val candidate = Scored(id, text, form, score, source, replace)
            scored.merge(id, candidate) { a, b -> if (b.score > a.score) b else a }
        }

        // 1) Candidatos esperados pela gramática.
        for ((slot, weight) in state.weights) {
            if (slot == Slot.PUNCT || slot == Slot.FUSE) continue
            currentCoroutineContext().ensureActive()
            for (form in res.index[slot].orEmpty()) {
                val gram = (if (slot == Slot.START) form.start / 9.0 else weight) * agreement(form, slot, state, request.context)
                if (gram > 0) offer(form, gram)
            }
        }
        // 2) Contração com a preposição anterior (em + a → na), substituindo a preposição.
        val prepToken = context.tokens.lastOrNull()
        if (state.fusePrep != null && prefix.isEmpty() && prepToken != null && prepToken.word == state.fusePrep) {
            val fuseWeight = state.weight(Slot.FUSE)
            val before = history(words.dropLast(1))
            res.contractions[state.fusePrep].orEmpty().forEach { form ->
                offer(form, fuseWeight, id = "f:${form.key}", replace = TextRange(prepToken.start, request.cursor), ngramHistory = before, previous = words.dropLast(1).lastOrNull())
            }
        }
        // 3) Continuações que só a estatística (corpus ou uso pessoal) sustenta, e prefixos digitados.
        currentCoroutineContext().ensureActive()
        for (form in res.lexicon.forms) {
            if (form.pos == Pos.PHRASE && !sentenceStart) continue
            val id = "w:${form.key}"
            if (id in scored) continue
            val natural = res.slotsOf(form).maxOfOrNull { slot -> state.weight(slot) * agreement(form, slot, state, request.context) } ?: 0.0
            if (natural == 0.0 && res.slotsOf(form).any { state.weight(it) > 0 }) {
                // Lugar esperado, mas concordância incompatível: só com prefixo digitado (nunca bloqueia o teclado).
                if (prefix.isNotEmpty()) offer(form, PREFIX_FLOOR / 2)
                continue
            }
            offer(form, natural)
        }

        // 4) Vocabulário amplo (dezenas de milhares de palavras) e grafia.
        val vocabulary = res.vocabulary
        fun offerWord(text: String, score: Double, id: String, replace: TextRange, source: SuggestionSource, pos: Pos = Pos.OTHER) {
            scored[id]?.let { existing ->
                // Já veio do léxico (com categoria e concordância): só sobe a pontuação, se for o caso.
                if (score > existing.score) scored[id] = Scored(id, existing.text, existing.form, score, existing.source, existing.range)
                return
            }
            val shown = if (capitalize) Text.capitalize(text) else text
            val form = Form(text, pos, text, 0.5)
            scored[id] = Scored(id, shown, form, score, source, replace)
        }
        if (vocabulary != null && context.prefix.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val typed = context.prefix
            val exact = vocabulary.complete(typed, VOCAB_COMPLETIONS)
            // Sem nenhuma palavra que comece assim: o começo tem erro; completa tolerando o erro.
            val options = exact.ifEmpty { if (vocabulary.isWord(typed)) emptyList() else vocabulary.fuzzyComplete(typed, VOCAB_COMPLETIONS) }
            options.forEachIndexed { i, word ->
                val mine = learner?.probability(history.first, history.second, word) ?: 0.0
                // Digitado igual, só sem acento ("agua" → "água"): é quase certamente a palavra pretendida.
                val accentOnly = if (Text.fold(word) == prefix) EXACT_BONUS else 0.0
                val score = VOCAB_BASE + VOCAB_WEIGHT * vocabulary.frequency(word) + PERSONAL_WEIGHT * sqrt(mine) + accentOnly - i * 0.001
                offerWord(word, score, "w:$word", range, if (mine > 0) SuggestionSource.PERSONAL else SuggestionSource.LEXICON)
            }
        }
        // Palavra anterior inexistente ("qero "): correção em primeiro lugar, substituindo só ela.
        val lastToken = context.tokens.lastOrNull()
        if (vocabulary != null && context.prefix.isEmpty() && lastToken != null && lastToken.word != Text.COMMA) {
            val original = request.text.substring(lastToken.start, lastToken.start + lastToken.word.length)
            val name = original.first().isUpperCase() && context.tokens.size > 1
            if (!name && original.any(Char::isLetter) && !vocabulary.isWord(original)) {
                val tokenRange = TextRange(lastToken.start, lastToken.start + original.length)
                vocabulary.corrections(original, MAX_CORRECTIONS).forEachIndexed { i, fixed ->
                    val text = if (original.first().isUpperCase()) Text.capitalize(fixed) else fixed
                    scored["c:$fixed"] = Scored("c:$fixed", text, Form(fixed, Pos.OTHER, fixed, 1.0), CORRECTION_SCORE - i * 0.01, SuggestionSource.LEXICON, tokenRange)
                }
            }
        }
        // 5) O que a pessoa costuma dizer aqui (aprendizado opt-in), inclusive palavras fora do léxico.
        if (learner != null && context.prefix.isEmpty()) {
            learner.continuations(history.first, history.second, PERSONAL_CONTINUATIONS).forEach { (words, p) ->
                if (vocabulary != null && words.any { !vocabulary.isWord(it) }) return@forEach
                val text = words.joinToString(" ")
                val score = PERSONAL_WEIGHT * sqrt(p) + if (sentenceStart) PERSONAL_START_BONUS else 0.0
                offerWord(text, score, "w:$text", range, SuggestionSource.PERSONAL, if (words.size > 1) Pos.PHRASE else Pos.OTHER)
            }
        }

        // Candidatos fracos demais ficam de fora: posição vazia é melhor que sugestão sem sentido.
        val useful = if (prefix.isEmpty()) scored.values.filter { it.score >= MIN_SCORE } else scored.values
        val marks = punctuation(state, context, history, request, res)
        val rowSize = request.context.connectorSlots.coerceIn(0, request.limit)
        if (rowSize > 0) {
            // Linha própria de conectivos: eles saem do resto da grade.
            val connectors = connectorRow(scored.values, rowSize, prefix, capitalize, sentenceStart, range, res, lastWord)
            val shown = connectors.mapTo(HashSet()) { it.form.key }
            // Linha vazia (depois de artigo, por exemplo): as posições dela voltam para as palavras.
            val rest = diversify(useful.filterNot { isLinker(it.form) || it.form.key in shown }, request.limit - connectors.size)
            return connectors.map { it.toSuggestion(request.revision, PredictionContext.CONNECTOR_PREFIX) } +
                rest.map { it.toSuggestion(request.revision) } + marks
        }
        val ranked = diversify(useful, request.limit).let { if (prefix.isEmpty()) promoteLinkers(it, useful) else it }
        return ranked.take(request.limit).map { it.toSuggestion(request.revision) } + marks
    }

    private fun isLinker(form: Form): Boolean = form.pos in LINKER_POS && !form.multiword && "pron" !in form.tags

    /**
     * Conectivos para a linha fixa: primeiro os que a gramática e a estatística esperam aqui
     * (com concordância: "uma" depois de "comer", "do"/"da" fundindo com "de"), depois os mais
     * comuns, para a linha nunca ficar vazia. No começo da frase, artigos e possessivos.
     */
    private fun connectorRow(
        candidates: Collection<Scored>,
        size: Int,
        prefix: String,
        capitalize: Boolean,
        sentenceStart: Boolean,
        range: TextRange,
        res: Resources,
        lastWord: String?,
    ): List<Scored> {
        val last = lastWord?.let(Junction::kind)
        // Depois de artigo, contração, possessivo ou demonstrativo vem o nome: a linha some e o
        // espaço volta para as palavras.
        if (prefix.isEmpty() && last != null && last != Junction.Kind.PREP && last != Junction.Kind.FUSING_PREP) return emptyList()
        val out = ArrayList<Scored>(size)
        val seen = HashSet<String>()
        // As contrações que reescrevem a preposição ("de" → "da") ficam fora da linha: lado a lado
        // com o "de" já escrito, parecem "de da" e tomam o lugar de "um", "uma"…
        // Depois de preposição a ordem é fixa ("um, uma, uns, umas…"): previsível para quem usa.
        if (last == null) candidates.filter { isLinker(it.form) && it.score >= CONNECTOR_MIN && !it.id.startsWith("f:") }
            .sortedWith(compareByDescending<Scored> { it.score }.thenBy { it.text })
            .forEach { if (out.size < size && seen.add(it.form.key)) out += it }
        val defaults = when {
            sentenceStart -> CONNECTORS_AT_START
            last == Junction.Kind.FUSING_PREP -> CONNECTORS_AFTER_PREP
            last != null -> CONNECTORS_AFTER_FREE_PREP
            else -> CONNECTORS_DEFAULT
        }
        for (key in defaults) {
            if (out.size >= size) break
            if (key in seen || (prefix.isNotEmpty() && !Text.fold(key).startsWith(prefix))) continue
            if (prefix.isEmpty() && !Junction.allows(lastWord, key)) continue
            val form = res.lexicon.lookup(key).firstOrNull { isLinker(it) } ?: continue
            seen += key
            val text = if (capitalize) Text.capitalize(form.text) else form.text
            out += Scored("w:${form.key}", text, form, 0.0, SuggestionSource.RULES, range)
        }
        return out
    }

    /**
     * Ordena e garante variedade: no máximo [MAX_PER_LEMMA] formas por lema, uma palavra solta
     * não repete o início de uma expressão melhor colocada ("gostaria" × "gostaria de") e uma
     * mesma categoria ocupa no máximo ~60% das posições, para que os infinitivos não escondam
     * substantivos, por exemplo. Estável e determinístico.
     */
    private fun diversify(candidates: Collection<Scored>, limit: Int): List<Scored> {
        val ordered = candidates
            .groupBy { it.form.pos to it.form.lemma }
            .flatMap { (key, group) -> if (key.first in DIVERSE) group.sortedByDescending { it.score }.take(MAX_PER_LEMMA) else group }
            .sortedWith(compareByDescending<Scored> { it.score }.thenBy { it.text })
        val expressionHeads = HashSet<String>()
        val kept = ArrayList<Scored>()
        for (candidate in ordered) {
            if (!candidate.form.multiword && candidate.form.key in expressionHeads && candidate.form.pos != Pos.PRON) continue
            if (candidate.form.multiword) expressionHeads += candidate.form.firstToken
            kept += candidate
        }
        val cap = maxOf(3, (limit * CATEGORY_SHARE).toInt())
        val perCategory = HashMap<Pos, Int>()
        val (first, overflow) = kept.partition { candidate ->
            val n = perCategory.merge(category(candidate.form.pos), 1, Int::plus)!!
            n <= cap
        }
        return (first + overflow).take(limit)
    }

    /**
     * Conectivos que a gramática espera ("de", "um", "do", "com", "meu") somem atrás de
     * substantivos e verbos com nota um pouco maior, e sem eles a pessoa não consegue montar a
     * frase só tocando ("Eu vou precisar" → "de"). Garante até [LINKER_QUOTA] deles entre os
     * primeiros lugares (no máximo dois da mesma classe); um conectivo já bem colocado não sai do lugar.
     */
    private fun promoteLinkers(list: List<Scored>, all: Collection<Scored>): List<Scored> {
        val linkers = ArrayList<Scored>()
        val perPos = HashMap<Pos, Int>()
        for (candidate in all.sortedWith(compareByDescending<Scored> { it.score }.thenBy { it.text })) {
            if (candidate.form.pos !in LINKER_POS || candidate.form.multiword || candidate.score < LINKER_MIN) continue
            if (perPos.merge(candidate.form.pos, 1, Int::plus)!! > 2) continue
            linkers += candidate
            if (linkers.size == LINKER_QUOTA) break
        }
        if (linkers.isEmpty()) return list
        val ids = linkers.mapTo(HashSet()) { it.id }
        val out = list.filterNot { it.id in ids }.toMutableList()
        linkers.forEachIndexed { i, linker ->
            val original = list.indexOfFirst { it.id == linker.id }.takeIf { it >= 0 } ?: Int.MAX_VALUE
            out.add(minOf(original, LINKER_POSITIONS[i], out.size), linker)
        }
        return out
    }

    private fun category(pos: Pos): Pos = if (pos == Pos.INF) Pos.VERB else pos

    private fun punctuation(state: State, context: Text.Context, history: Pair<String, String>, request: PredictionRequest, res: Resources): List<Suggestion> {
        if (context.tokens.isEmpty() && context.prefix.isEmpty()) return emptyList()
        val base = maxOf(state.weight(Slot.PUNCT), if (context.prefix.isNotEmpty()) 0.5 else 0.1)
        val lastIsInterjection = state.lastWord?.let { word -> res.lexicon.lookup(word).any { it.pos == Pos.INTJ } } == true ||
            state.lastWord == "não" && context.tokens.size == 1
        val factors = linkedMapOf(
            "." to if (state.question) 0.6 else 1.0,
            "?" to if (state.question) 1.3 else 0.5,
            "!" to if (lastIsInterjection) 0.9 else 0.35,
            "," to if (lastIsInterjection) 0.95 else 0.3,
        )
        val cursorRange = TextRange(request.cursor, request.cursor)
        return factors.map { (mark, factor) ->
            val ngram = res.ngrams.probability(history.first, history.second, mark)
            Suggestion("p:$mark", cursorRange, mark, SuggestionSource.RULES, base * factor + NGRAM_WEIGHT * sqrt(ngram), request.revision, SuggestionKind.PUNCTUATION)
        }.sortedByDescending { it.score }
    }

    private fun agreement(form: Form, slot: Slot, state: State, context: PredictionContext): Double = when (slot) {
        Slot.VERB -> {
            val target = state.subject?.person ?: state.defaultPerson
            when {
                form.persons.isEmpty() || target in form.persons -> 1.0
                state.subject == null -> 0.3
                else -> 0.0
            }
        }
        Slot.NOUN -> semantic(form, state) * nounAgreement(form, state)
        Slot.ADJ -> adjective(form, state, context)
        Slot.INTJ, Slot.START -> if (form.pos == Pos.INTJ && form.gender != null) speaker(form.gender, context.speakerGender) else 1.0
        else -> 1.0
    }

    /** Preferência de sentido: "beber um" → bebidas primeiro; outros substantivos continuam disponíveis. */
    private fun semantic(form: Form, state: State): Double = when {
        state.prefers.isEmpty() -> 1.0
        form.classes.any { it in state.prefers } -> SEMANTIC_MATCH
        form.classes.isEmpty() -> 0.9
        else -> SEMANTIC_MISMATCH
    }

    private fun nounAgreement(form: Form, state: State): Double {
        val target = state.nominal
        return when {
            target == null -> if (form.number == Num.P) 0.55 else 1.0
            target.gender != null && form.gender != null && target.gender != form.gender -> 0.0
            target.number != null && form.number != null && target.number != form.number -> 0.0
            else -> 1.0
        }
    }

    private fun adjective(form: Form, state: State, context: PredictionContext): Double {
        val target = state.nominal ?: state.subject
        val number = target?.number ?: Num.S
        if (form.number != null && form.number != number) return if (target == null) 0.5 else 0.0
        val gender = target?.gender
        if (gender != null) return if (form.gender == null || form.gender == gender) 1.0 else 0.0
        // Gênero desconhecido: para "eu"/"nós"/sem sujeito, ordena pelo gênero de quem fala; nunca bloqueia.
        val firstPerson = target?.person == null || target.person == Person.P1S || target.person == Person.P1P
        return if (firstPerson && form.gender != null) speaker(form.gender, context.speakerGender) else 0.9
    }

    private fun speaker(gender: Gender, speaker: SpeakerGender): Double = when (speaker) {
        SpeakerGender.UNSPECIFIED -> 0.9
        SpeakerGender.FEMININE -> if (gender == Gender.F) 1.0 else 0.75
        SpeakerGender.MASCULINE -> if (gender == Gender.M) 1.0 else 0.75
    }

    /**
     * Probabilidade da sequência inteira para expressões ("a gente" não herda a força de "a"):
     * produto das probabilidades token a token, com piso para continuações não vistas.
     */
    private fun chain(model: NgramModel, history: Pair<String, String>, form: Form): Double {
        var (h2, h1) = history
        var p = 1.0
        form.key.split(' ').forEachIndexed { i, token ->
            val step = model.probability(h2, h1, token)
            p *= if (i == 0) step else maxOf(step, UNSEEN_CONTINUATION)
            h2 = h1
            h1 = token
        }
        return p
    }

    private fun history(words: List<String>): Pair<String, String> {
        val h1 = words.lastOrNull() ?: Text.SENTENCE_START
        val h2 = words.getOrNull(words.size - 2) ?: Text.SENTENCE_START
        return h2 to h1
    }

    private class Scored(val id: String, val text: String, val form: Form, val score: Double, val source: SuggestionSource, val range: TextRange) {
        fun toSuggestion(revision: Long, idPrefix: String = "") = Suggestion(idPrefix + id, range, text, source, score, revision, form.kind)
    }

    /** [vocabularyLoader]: vocabulário amplo, usado só depois de carregado ([warmUpVocabulary]). */
    internal class Resources(val lexicon: Lexicon, val ngrams: NgramModel, private val vocabularyLoader: Lazy<Vocabulary>? = null) {
        val vocabulary: Vocabulary? get() = vocabularyLoader?.takeIf { it.isInitialized() }?.value

        fun loadVocabulary(): Vocabulary? = vocabularyLoader?.value

        val grammar = Grammar(lexicon)
        private val slots: Map<Form, List<Slot>> = lexicon.forms.associateWith(::slotsFor)
        val index: Map<Slot, List<Form>> = EnumMap<Slot, List<Form>>(Slot::class.java).apply {
            for (slot in Slot.entries) put(slot, lexicon.forms.filter { slot in slots.getValue(it) })
        }
        val contractions: Map<String, List<Form>> = lexicon.forms
            .filter { it.pos == Pos.CONTR && it.article != null && it.prep != null }
            .groupBy { it.prep!! }

        fun slotsOf(form: Form): List<Slot> = slots[form].orEmpty()

        private fun slotsFor(form: Form): List<Slot> {
            val result = ArrayList<Slot>()
            if (form.start > 0) result += Slot.START
            when (form.pos) {
                Pos.PRON -> {
                    result += Slot.SUBJECT
                    if ("obj" in form.tags) result += Slot.OBJ
                }
                Pos.OBJ -> result += Slot.OBJ
                Pos.CLITIC -> result += Slot.CLITIC
                Pos.NEG -> result += Slot.NEG
                Pos.QW -> result += Slot.QW
                Pos.INTJ -> result += Slot.INTJ
                Pos.CONJ -> result += Slot.CONJ
                Pos.ADV -> result += Slot.ADV
                Pos.LOC -> {
                    if ("dir" !in form.tags || "loc" in form.tags) result += Slot.LOC
                    if ("dir" in form.tags) result += Slot.DIR
                }
                Pos.ART -> result += Slot.ART
                Pos.POSS, Pos.DEM, Pos.NUM -> result += Slot.DET
                Pos.PREP -> {
                    result += Slot.PREP
                    when (form.key) {
                        "de" -> result += Slot.PREP_DE
                        "com" -> result += Slot.PREP_COM
                        "para", "pra" -> result += Slot.PREP_PARA
                        "em" -> result += Slot.PREP_EM
                    }
                }
                Pos.CONTR -> result += Slot.CONTR
                Pos.VERB -> result += Slot.VERB
                Pos.INF -> result += Slot.INF
                Pos.NOUN -> result += Slot.NOUN
                Pos.ADJ -> result += Slot.ADJ
                Pos.PHRASE, Pos.OTHER -> Unit
            }
            return result
        }

        companion object {
            fun load(): Resources = Resources(Lexicon.loadDefault(), NgramModel.loadDefault(), lazy { Vocabulary.default })
        }
    }

    private companion object {
        const val LANGUAGE = "pt-BR"
        const val NGRAM_WEIGHT = 0.9
        const val PERSONAL_WEIGHT = 1.1
        const val PREFIX_FLOOR = 0.12
        const val STAT_ONLY_MIN = 0.05
        const val STAT_ONLY_FACTOR = 0.8
        const val MAX_PER_LEMMA = 2
        const val CATEGORY_SHARE = 0.6
        const val UNSEEN_CONTINUATION = 0.1
        const val MIN_SCORE = 0.2
        const val VOCAB_COMPLETIONS = 8
        const val VOCAB_BASE = 0.05
        const val VOCAB_WEIGHT = 0.25
        const val MAX_CORRECTIONS = 2
        const val CORRECTION_SCORE = 5.0
        const val EXACT_BONUS = 1.0
        const val PERSONAL_CONTINUATIONS = 4
        const val PERSONAL_START_BONUS = 0.3
        const val SEMANTIC_MATCH = 1.3
        const val SEMANTIC_MISMATCH = 0.65
        /** Conectivos com lugar garantido, e em que posição da lista (a grade mostra ~6 do motor lexical). */
        const val LINKER_QUOTA = 3
        const val LINKER_MIN = 0.5
        val LINKER_POSITIONS = intArrayOf(1, 2, 4)
        val LINKER_POS = setOf(Pos.PREP, Pos.ART, Pos.CONTR, Pos.POSS, Pos.DEM)

        /** Linha de conectivos: nota mínima para "esperado aqui" e os mais comuns para completar. */
        const val CONNECTOR_MIN = 0.15
        val CONNECTORS_DEFAULT = listOf("de", "um", "uma", "o", "a", "para", "com", "do", "da", "em", "no", "na")
        val CONNECTORS_AT_START = listOf("o", "a", "um", "uma", "meu", "minha", "os", "as")
        val CONNECTORS_AFTER_PREP = listOf("um", "uma", "uns", "umas", "meu", "minha", "meus", "minhas")
        val CONNECTORS_AFTER_FREE_PREP = listOf("o", "a", "um", "uma", "meu", "minha", "os", "as")
        val DIVERSE = setOf(Pos.VERB, Pos.INF, Pos.NOUN, Pos.ADJ)
    }
}
