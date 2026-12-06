package br.com.capixalma.engine.prediction

import br.com.capixalma.core.domain.prediction.SuggestionKind

/** [OTHER]: palavra do vocabulário amplo, sem categoria gramatical conhecida. */
internal enum class Pos { PRON, OBJ, CLITIC, NEG, QW, INTJ, CONJ, ADV, LOC, ART, POSS, DEM, NUM, PREP, CONTR, VERB, INF, NOUN, ADJ, PHRASE, OTHER }

internal enum class Gender { M, F }

internal enum class Num { S, P }

internal enum class Person(val number: Num) { P1S(Num.S), P3S(Num.S), P1P(Num.P), P3P(Num.P) }

internal enum class Tense(val prior: Double) { PRES(1.0), COND(0.5), IMPF(0.4), PERF(0.45) }

/** O que um verbo (ou expressão) pede depois de si. */
internal enum class Comp { INF, NP, DE, ADJ, COM, LOC, DIR, PARA, QUE, END }

/**
 * Uma forma de superfície do léxico já flexionada. Expressões de várias palavras
 * (EXPR) entram com a categoria que ocupam na frase ([pos]) e [multiword] verdadeiro.
 */
internal data class Form(
    val text: String,
    val pos: Pos,
    val lemma: String,
    val weight: Double,
    val gender: Gender? = null,
    val number: Num? = null,
    val persons: Set<Person> = emptySet(),
    val tense: Tense? = null,
    val comp: Set<Comp> = emptySet(),
    val prep: String? = null,
    val article: String? = null,
    val start: Double = 0.0,
    val tags: Set<String> = emptySet(),
    /** Classes de sentido do substantivo (bebida, corpo, lugar…). */
    val classes: Set<String> = emptySet(),
    /** Classes de substantivo que esta palavra prefere a seguir (beber → bebida). */
    val prefers: Set<String> = emptySet(),
) {
    val multiword: Boolean = ' ' in text
    val key: String = text.lowercase()
    val folded: String = Text.fold(text)
    val firstToken: String = key.substringBefore(' ')

    val kind: SuggestionKind
        get() = when (pos) {
            Pos.PRON, Pos.OBJ, Pos.CLITIC -> SuggestionKind.PRONOUN
            Pos.VERB, Pos.INF -> if (multiword) SuggestionKind.EXPRESSION else SuggestionKind.VERB
            Pos.ART, Pos.POSS, Pos.DEM, Pos.NUM -> SuggestionKind.ARTICLE
            Pos.PREP -> SuggestionKind.PREPOSITION
            Pos.CONTR -> SuggestionKind.CONTRACTION
            Pos.NOUN -> if (multiword) SuggestionKind.EXPRESSION else SuggestionKind.NOUN
            Pos.ADJ -> SuggestionKind.ADJECTIVE
            Pos.PHRASE -> SuggestionKind.PHRASE
            else -> if (multiword) SuggestionKind.EXPRESSION else SuggestionKind.WORD
        }
}

/**
 * Léxico pt-BR carregado de um recurso versionado (ADR 0008). Imutável depois de criado;
 * seguro para leitura concorrente.
 */
internal class Lexicon(val version: String, val forms: List<Form>) {
    private val byKey: Map<String, List<Form>> = forms.groupBy { it.key }

    /** Leituras possíveis de uma palavra já escrita (minúscula). */
    fun lookup(word: String): List<Form> = byKey[word.lowercase()].orEmpty()

    /** Expressão de várias palavras que termina exatamente nos tokens dados, se houver. */
    fun expressionEnding(tokens: List<String>): Form? {
        for (length in MAX_EXPR_TOKENS downTo 2) {
            if (tokens.size < length) continue
            val candidate = tokens.takeLast(length).joinToString(" ")
            byKey[candidate]?.firstOrNull()?.let { return it }
        }
        return null
    }

    companion object {
        private const val MAX_EXPR_TOKENS = 4
        private const val RESOURCE = "/br/com/capixalma/engine/prediction/pt-BR.lex"

        fun loadDefault(): Lexicon {
            val stream = Lexicon::class.java.getResourceAsStream(RESOURCE) ?: error("Léxico ausente: $RESOURCE")
            return stream.bufferedReader(Charsets.UTF_8).use { parse(it.readLines()) }
        }

        fun parse(lines: List<String>): Lexicon {
            var version = "?"
            val forms = ArrayList<Form>()
            lines.forEachIndexed { index, raw ->
                val line = raw.trim()
                when {
                    line.isEmpty() || line.startsWith("#") -> Unit
                    line.startsWith("@") -> {
                        val (key, value) = line.drop(1).split('=', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                        if (key == "format") require(value == "1") { "Formato de léxico não suportado: $value" }
                        if (key == "version") version = value
                    }
                    else -> {
                        val parts = line.split('|')
                        require(parts.size == 4) { "Linha ${index + 1} do léxico inválida" }
                        val attrs = attributes(parts[2])
                        val classes = attrs["cls"]?.split(',')?.map { it.trim() }?.toSet().orEmpty()
                        val prefers = attrs["sem"]?.split(',')?.map { it.trim() }?.toSet().orEmpty()
                        forms += Morphology.expand(parts[0], parts[1], attrs, parts[3].toDouble() / 9.0)
                            .map { if (classes.isEmpty() && prefers.isEmpty()) it else it.copy(classes = classes, prefers = prefers) }
                    }
                }
            }
            return Lexicon(version, forms)
        }

        private fun attributes(raw: String): Map<String, String> =
            raw.split(';').filter { it.isNotBlank() }.associate { item ->
                val (key, value) = item.split('=', limit = 2).let { it[0].trim() to it.getOrElse(1) { "" }.trim() }
                key to value
            }
    }
}

/** Flexão regular do português com exceções declaradas no léxico. */
internal object Morphology {
    fun expand(type: String, text: String, attrs: Map<String, String>, weight: Double): List<Form> {
        val start = attrs["start"]?.toDouble() ?: 0.0
        val tags = attrs["tag"]?.split(',')?.map { it.trim() }?.toSet().orEmpty()
        val gender = attrs["g"]?.let { if (it == "f") Gender.F else Gender.M }
        val number = attrs["n"]?.let { if (it == "p") Num.P else Num.S }
        val persons = attrs["p"]?.split(',')?.map(::person)?.toSet().orEmpty()
        val comp = attrs["comp"]?.split(',')?.map { Comp.valueOf(it.trim()) }?.toSet().orEmpty()
        return when (type) {
            "PRON" -> listOf(Form(text, Pos.PRON, text, weight, gender, persons.firstOrNull()?.number, persons, start = start, tags = tags))
            "OBJ" -> listOf(Form(text, Pos.OBJ, text, weight, start = start, tags = tags))
            "CLITIC", "NEG", "QW", "INTJ", "CONJ", "PREP", "PHRASE" ->
                listOf(Form(text, Pos.valueOf(type), text, weight, gender, number, start = start, tags = tags))
            "ADV" -> listOf(Form(text, if ("loc" in tags) Pos.LOC else Pos.ADV, text, weight, start = start, tags = tags))
            "ART", "POSS", "DEM", "NUM" -> listOf(Form(text, Pos.valueOf(type), text, weight, gender, number, start = start, tags = tags))
            "CONTR" -> listOf(Form(text, Pos.CONTR, text, weight, gender, number, prep = attrs["prep"], article = attrs["art"], tags = tags))
            "NOUN" -> nouns(text, attrs, gender ?: Gender.M, number, weight, tags)
            "ADJ" -> adjectives(text, attrs, weight)
            "VERB" -> verbs(text, attrs, comp, weight, start, tags)
            "EXPR" -> listOf(expression(text, attrs, gender, number, persons, comp, weight, start, tags))
            else -> error("Tipo de entrada desconhecido: $type")
        }
    }

    private fun person(code: String): Person = when (code.trim()) {
        "1s" -> Person.P1S
        "3s" -> Person.P3S
        "1p" -> Person.P1P
        "3p" -> Person.P3P
        else -> error("Pessoa inválida: $code")
    }

    private fun expression(
        text: String,
        attrs: Map<String, String>,
        gender: Gender?,
        number: Num?,
        persons: Set<Person>,
        comp: Set<Comp>,
        weight: Double,
        start: Double,
        tags: Set<String>,
    ): Form {
        val pos = Pos.valueOf(requireNotNull(attrs["as"]) { "EXPR sem 'as': $text" })
        val tense = if (pos == Pos.VERB) Tense.PRES else null
        return Form(text, pos, text, weight, gender, number ?: persons.firstOrNull()?.number, persons, tense, comp, start = start, tags = tags)
    }

    private fun nouns(text: String, attrs: Map<String, String>, gender: Gender, number: Num?, weight: Double, tags: Set<String>): List<Form> {
        if (number == Num.P) return listOf(Form(text, Pos.NOUN, text, weight, gender, Num.P, tags = tags))
        val plural = attrs["pl"] ?: plural(text)
        return listOf(
            Form(text, Pos.NOUN, text, weight, gender, Num.S, tags = tags),
            Form(plural, Pos.NOUN, text, weight * PLURAL_WEIGHT, gender, Num.P, tags = tags),
        )
    }

    private fun adjectives(text: String, attrs: Map<String, String>, weight: Double): List<Form> {
        val feminine = attrs["f"] ?: feminine(text)
        val plural = attrs["pl"] ?: plural(text)
        val femininePlural = attrs["fpl"] ?: plural(feminine)
        return listOf(
            Form(text, Pos.ADJ, text, weight, Gender.M, Num.S),
            Form(feminine, Pos.ADJ, text, weight, Gender.F, Num.S),
            Form(plural, Pos.ADJ, text, weight * PLURAL_WEIGHT, Gender.M, Num.P),
            Form(femininePlural, Pos.ADJ, text, weight * PLURAL_WEIGHT, Gender.F, Num.P),
        ).distinctBy { Triple(it.text, it.gender, it.number) }
    }

    private fun verbs(infinitive: String, attrs: Map<String, String>, comp: Set<Comp>, weight: Double, start: Double, tags: Set<String>): List<Form> {
        val forms = ArrayList<Form>()
        forms += Form(infinitive, Pos.INF, infinitive, weight, comp = comp, tags = tags)
        val tables = mapOf(
            Tense.PRES to (attrs["pres"]?.split(',') ?: present(infinitive)),
            Tense.IMPF to (attrs["impf"]?.split(',') ?: imperfect(infinitive)),
            Tense.PERF to (attrs["perf"]?.split(',') ?: perfect(infinitive)),
            Tense.COND to (attrs["cond"]?.split(',') ?: conditional(infinitive)),
        )
        for ((tense, table) in tables) {
            require(table.size == 4) { "Conjugação incompleta: $infinitive $tense" }
            // A mesma forma pode servir a várias pessoas (ex.: "queria" = eu/ele).
            Person.entries.zip(table.map { it.trim() }).groupBy({ it.second }, { it.first }).forEach { (surface, persons) ->
                val prior = if (tense == Tense.COND && "cond" in tags) 0.95 else tense.prior
                val startWeight = if (tense == Tense.PRES && Person.P1S in persons) start else 0.0
                forms += Form(surface, Pos.VERB, infinitive, weight * prior, persons = persons.toSet(), tense = tense, comp = comp, start = startWeight, tags = tags)
            }
        }
        return forms
    }

    private fun stem(infinitive: String) = infinitive.dropLast(2)

    private fun ending(infinitive: String) = infinitive.takeLast(2)

    fun present(inf: String): List<String> {
        val s = stem(inf)
        return when (ending(inf)) {
            "ar" -> listOf("${s}o", "${s}a", "${s}amos", "${s}am")
            "er" -> listOf("${s}o", "${s}e", "${s}emos", "${s}em")
            else -> listOf("${s}o", "${s}e", "${s}imos", "${s}em")
        }
    }

    fun imperfect(inf: String): List<String> {
        val s = stem(inf)
        return if (ending(inf) == "ar") {
            listOf("${s}ava", "${s}ava", "${s}ávamos", "${s}avam")
        } else {
            listOf("${s}ia", "${s}ia", "${s}íamos", "${s}iam")
        }
    }

    fun perfect(inf: String): List<String> {
        val s = stem(inf)
        return when (ending(inf)) {
            "ar" -> listOf("${s}ei", "${s}ou", "${s}amos", "${s}aram")
            "er" -> listOf("${s}i", "${s}eu", "${s}emos", "${s}eram")
            else -> listOf("${s}i", "${s}iu", "${s}imos", "${s}iram")
        }
    }

    fun conditional(inf: String): List<String> = listOf("${inf}ia", "${inf}ia", "${inf}íamos", "${inf}iam")

    fun plural(word: String): String = when {
        word.endsWith("ão") -> word.dropLast(2) + "ões"
        word.endsWith("m") -> word.dropLast(1) + "ns"
        word.endsWith("l") -> word.dropLast(1) + "is"
        word.endsWith("r") || word.endsWith("z") -> word + "es"
        word.endsWith("s") -> word
        else -> word + "s"
    }

    fun feminine(word: String): String = when {
        word.endsWith("o") -> word.dropLast(1) + "a"
        else -> word
    }

    private const val PLURAL_WEIGHT = 0.7
}
