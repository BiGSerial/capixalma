package br.com.capixalma.engine.prediction

import java.util.EnumMap

/** Lugares sintáticos que a próxima palavra pode ocupar. */
internal enum class Slot { START, SUBJECT, VERB, INF, NOUN, ADJ, ART, DET, PREP, PREP_DE, PREP_COM, PREP_PARA, PREP_EM, CONTR, FUSE, LOC, DIR, ADV, NEG, CLITIC, QW, INTJ, CONJ, OBJ, PHRASE, PUNCT }

internal data class Agreement(val person: Person?, val gender: Gender?, val number: Num?)

/**
 * Resultado da análise da frase atual (não só da última palavra):
 * pesos por lugar sintático, sujeito, concordância esperada e se a frase é pergunta.
 */
internal class State(
    val weights: EnumMap<Slot, Double>,
    val subject: Agreement?,
    /** Concordância para substantivo/adjetivo logo após determinante, contração ou substantivo. */
    val nominal: Agreement?,
    val question: Boolean,
    val atStart: Boolean,
    /** Pessoa assumida quando não há sujeito explícito ("Não quero" → eu; "Onde está" → ele). */
    val defaultPerson: Person,
    /** Preposição final que pode fundir com artigo (em + a → na). */
    val fusePrep: String?,
    /** Última palavra lida e palavras transparentes já usadas (para não repetir). */
    val lastWord: String?,
    val skipped: Set<String>,
    val verbSeen: Boolean,
    /** Classes de sentido preferidas para o próximo substantivo (do verbo/substantivo que governa). */
    val prefers: Set<String> = emptySet(),
) {
    fun weight(slot: Slot): Double = weights[slot] ?: 0.0
}

/** Análise baseada em regras simples do português brasileiro (ADR 0008). */
internal class Grammar(private val lexicon: Lexicon) {
    fun analyze(words: List<String>): State {
        if (words.isEmpty()) return startState()
        val subject = detectSubject(words)
        val question = detectQuestion(words)
        val verbSeen = words.any { word -> lexicon.lookup(word).any { it.pos == Pos.VERB } }
        var index = words.lastIndex
        val skipped = LinkedHashSet<String>()
        while (index >= 0 && words[index] in TRANSPARENT) {
            skipped += words[index]
            index--
        }
        val weights = EnumMap<Slot, Double>(Slot::class.java)
        var nominal: Agreement? = null
        var fusePrep: String? = null
        var defaultPerson = if (words.firstOrNull()?.let(::isQuestionWord) == true) Person.P3S else Person.P1S

        if (index < 0) {
            // Só palavras transparentes: "Não", "Me", "Também".
            if ("me" in skipped || "te" in skipped) defaultPerson = Person.P3S
            put(weights, Slot.VERB, 1.0)
            put(weights, Slot.CLITIC, 0.35)
            put(weights, Slot.PUNCT, 0.6)
            put(weights, Slot.INTJ, 0.3)
            put(weights, Slot.ADV, 0.3)
        } else {
            val governor = words[index]
            val head = words.subList(0, index + 1)
            val readings = readings(head)
            if (readings.isEmpty()) {
                unknownWord(weights, verbSeen)
            }
            val afterQuestion = (0 until index).all { i -> lexicon.lookup(words[i]).any { it.pos == Pos.QW } || words[i] in TRANSPARENT } &&
                index > 0 && lexicon.expressionEnding(words.subList(0, index))?.pos.let { it == null || it == Pos.QW }
            for (reading in readings) {
                val previous = words.getOrNull(index - (if (reading.multiword) reading.text.count { it == ' ' } + 1 else 1))
                if (afterQuestion && reading.pos == Pos.VERB) {
                    // "Onde está …", "O que você …": depois de pergunta, vem o sujeito.
                    put(weights, Slot.ART, 0.9)
                    put(weights, Slot.DET, 0.9)
                    put(weights, Slot.SUBJECT, 0.7)
                    put(weights, Slot.OBJ, 0.5)
                    put(weights, Slot.NOUN, 0.5)
                    put(weights, Slot.PUNCT, 0.6)
                    continue
                }
                nominal = expect(reading, previous, index, verbSeen, weights) ?: nominal
                if (reading.pos == Pos.PREP && governor in FUSABLE) fusePrep = governor
                if (reading.pos == Pos.QW && subject == null) defaultPerson = Person.P3S
            }
        }
        // Não repetir negação/pronome oblíquo que acabou de ser usado.
        if ("não" in skipped || "nunca" in skipped) weights.remove(Slot.NEG)
        if (skipped.any { it in CLITICS }) weights.remove(Slot.CLITIC)
        return State(
            weights = weights,
            subject = subject,
            nominal = nominal,
            question = question,
            atStart = false,
            defaultPerson = subject?.person ?: defaultPerson,
            fusePrep = fusePrep,
            lastWord = words.last(),
            skipped = skipped,
            verbSeen = verbSeen,
            prefers = if (index >= 0) preferences(words, index) else emptySet(),
        )
    }

    /** Preferência de sentido do governante mais próximo, saltando artigos, preposições e contrações. */
    private fun preferences(words: List<String>, from: Int): Set<String> {
        var i = from
        while (i >= 0) {
            val forms = lexicon.lookup(words[i])
            if (forms.isNotEmpty() && forms.all { it.pos in LINKERS }) {
                i--
                continue
            }
            return forms.flatMap { it.prefers }.toSet()
        }
        return emptySet()
    }

    private fun startState(): State {
        val weights = EnumMap<Slot, Double>(Slot::class.java)
        weights[Slot.START] = 1.0
        return State(weights, null, null, question = false, atStart = true, defaultPerson = Person.P1S, fusePrep = null, lastWord = null, skipped = emptySet(), verbSeen = false)
    }

    /** Leituras da última palavra: expressão fixa que termina nela tem prioridade. */
    private fun readings(head: List<String>): List<Form> {
        val expression = lexicon.expressionEnding(head)
        if (expression != null && expression.pos in EXPRESSION_STATES) return listOf(expression)
        val word = head.last()
        if (word == Text.COMMA) return listOf(COMMA_FORM)
        return lexicon.lookup(word).distinctBy { Triple(it.pos, it.gender, it.number) }
    }

    /** Preenche os pesos para uma leitura. Retorna a concordância nominal esperada, se houver. */
    private fun expect(form: Form, previous: String?, index: Int, verbSeen: Boolean, w: EnumMap<Slot, Double>): Agreement? {
        when (form.pos) {
            Pos.PRON -> {
                val asSubject = previous == null || previous == Text.COMMA || lexicon.lookup(previous).any { it.pos == Pos.CONJ }
                if (asSubject) {
                    put(w, Slot.VERB, 1.0)
                    put(w, Slot.NEG, 0.95)
                    put(w, Slot.CLITIC, 0.45)
                    put(w, Slot.ADV, 0.3)
                    put(w, Slot.PUNCT, 0.15)
                } else {
                    endOfPhrase(w)
                }
            }
            Pos.OBJ -> {
                endOfPhrase(w)
                if (index == 0) put(w, Slot.VERB, 0.5)
            }
            Pos.VERB, Pos.INF -> {
                complement(form.comp, w)
                put(w, Slot.PUNCT, if (form.comp == setOf(Comp.INF)) 0.15 else 0.3)
                put(w, Slot.ADV, 0.3)
            }
            Pos.ART, Pos.POSS, Pos.DEM, Pos.NUM -> {
                put(w, Slot.NOUN, 1.0)
                put(w, Slot.ADJ, 0.15)
                return Agreement(null, form.gender, form.number)
            }
            Pos.PREP -> preposition(form.key, w)
            Pos.CONTR -> {
                if ("pron" in form.tags) {
                    endOfPhrase(w)
                } else {
                    put(w, Slot.NOUN, 1.0)
                    put(w, Slot.ADJ, 0.15)
                    return Agreement(null, form.gender, form.number)
                }
            }
            Pos.NOUN -> {
                put(w, Slot.CONTR, 0.7)
                put(w, Slot.PREP_DE, 0.65)
                put(w, Slot.PREP_COM, 0.35)
                put(w, Slot.PREP_PARA, 0.35)
                put(w, Slot.PREP_EM, 0.3)
                put(w, Slot.PREP, 0.25)
                put(w, Slot.ADJ, 0.6)
                put(w, Slot.PUNCT, 0.8)
                put(w, Slot.CONJ, 0.5)
                put(w, Slot.ADV, 0.45)
                if (!verbSeen) put(w, Slot.VERB, 0.7)
                return Agreement(if (form.number == Num.P) Person.P3P else Person.P3S, form.gender, form.number)
            }
            Pos.ADJ -> {
                put(w, Slot.PUNCT, 0.9)
                put(w, Slot.CONJ, 0.5)
                put(w, Slot.ADV, 0.45)
                put(w, Slot.PREP_DE, 0.2)
                put(w, Slot.PREP_COM, 0.2)
            }
            Pos.ADV -> {
                if ("int" in form.tags) {
                    put(w, Slot.ADJ, 1.0)
                    put(w, Slot.NOUN, 0.5)
                    put(w, Slot.ADV, 0.6)
                    put(w, Slot.PUNCT, 0.3)
                } else {
                    endOfPhrase(w)
                    if (!verbSeen) {
                        put(w, Slot.SUBJECT, 0.5)
                        put(w, Slot.VERB, 0.6)
                    }
                }
            }
            Pos.LOC -> endOfPhrase(w)
            Pos.QW -> {
                put(w, Slot.VERB, 1.0)
                put(w, Slot.SUBJECT, 0.7)
                if (form.key == "que" || form.key == "qual") put(w, Slot.NOUN, 0.5)
                put(w, Slot.CLITIC, 0.3)
            }
            Pos.INTJ -> {
                put(w, Slot.PUNCT, 1.0)
                put(w, Slot.CONJ, 0.2)
            }
            Pos.CONJ -> {
                if (form.key == Text.COMMA) {
                    put(w, Slot.SUBJECT, 0.6)
                    put(w, Slot.ADV, 0.6)
                    put(w, Slot.INTJ, 0.7)
                    put(w, Slot.VERB, 0.5)
                    put(w, Slot.QW, 0.3)
                    put(w, Slot.NOUN, 0.3)
                } else {
                    put(w, Slot.SUBJECT, 0.85)
                    put(w, Slot.VERB, 0.7)
                    put(w, Slot.NEG, 0.5)
                    put(w, Slot.NOUN, 0.45)
                    put(w, Slot.ART, 0.45)
                    put(w, Slot.DET, 0.4)
                    put(w, Slot.ADV, 0.4)
                    put(w, Slot.INF, 0.3)
                    put(w, Slot.ADJ, 0.3)
                }
            }
            Pos.PHRASE -> put(w, Slot.START, 1.0)
            Pos.NEG, Pos.CLITIC -> put(w, Slot.VERB, 1.0)
            Pos.OTHER -> Unit // só existe em sugestões do vocabulário amplo, nunca no léxico
        }
        return null
    }

    private fun complement(comp: Set<Comp>, w: EnumMap<Slot, Double>) {
        for (c in comp) {
            when (c) {
                Comp.INF -> {
                    put(w, Slot.INF, 1.0)
                    put(w, Slot.CLITIC, 0.5)
                }
                Comp.NP -> {
                    put(w, Slot.ART, 0.8)
                    put(w, Slot.NOUN, 0.85)
                    put(w, Slot.DET, 0.6)
                    put(w, Slot.OBJ, 0.4)
                }
                Comp.DE -> put(w, Slot.PREP_DE, 0.9)
                Comp.ADJ -> {
                    put(w, Slot.ADJ, 1.0)
                    put(w, Slot.ADV, 0.6)
                }
                Comp.COM -> put(w, Slot.PREP_COM, 0.9)
                Comp.LOC -> {
                    put(w, Slot.LOC, 0.85)
                    put(w, Slot.PREP_EM, 0.4)
                    put(w, Slot.CONTR, 0.3)
                }
                Comp.DIR -> {
                    put(w, Slot.DIR, 0.85)
                    put(w, Slot.PREP_PARA, 0.5)
                    put(w, Slot.CONTR, 0.3)
                }
                Comp.PARA -> put(w, Slot.PREP_PARA, 0.85)
                Comp.QUE -> put(w, Slot.CONJ, 0.5)
                Comp.END -> {
                    put(w, Slot.PUNCT, 0.8)
                    put(w, Slot.ADV, 0.6)
                }
            }
        }
    }

    private fun preposition(prep: String, w: EnumMap<Slot, Double>) {
        when (prep) {
            "de" -> {
                put(w, Slot.INF, 0.8)
                put(w, Slot.NOUN, 0.8)
                put(w, Slot.FUSE, 0.7)
                put(w, Slot.OBJ, 0.4)
                put(w, Slot.DET, 0.3)
            }
            "em" -> {
                put(w, Slot.FUSE, 0.9)
                put(w, Slot.NOUN, 0.5)
                put(w, Slot.DET, 0.3)
            }
            "com" -> {
                put(w, Slot.NOUN, 1.0)
                put(w, Slot.OBJ, 0.6)
                put(w, Slot.ART, 0.55)
                put(w, Slot.DET, 0.55)
            }
            "para", "pra" -> {
                put(w, Slot.INF, 0.8)
                put(w, Slot.NOUN, 0.6)
                put(w, Slot.ART, 0.6)
                put(w, Slot.OBJ, 0.6)
                put(w, Slot.DET, 0.45)
            }
            "por" -> {
                put(w, Slot.FUSE, 0.8)
                put(w, Slot.NOUN, 0.5)
                put(w, Slot.INF, 0.3)
            }
            "a" -> {
                put(w, Slot.FUSE, 0.8)
                put(w, Slot.INF, 0.6)
            }
            else -> {
                put(w, Slot.NOUN, 0.8)
                put(w, Slot.ART, 0.6)
                put(w, Slot.DET, 0.5)
                put(w, Slot.INF, 0.4)
            }
        }
    }

    private fun endOfPhrase(w: EnumMap<Slot, Double>) {
        put(w, Slot.PUNCT, 0.85)
        put(w, Slot.CONJ, 0.4)
        put(w, Slot.ADV, 0.4)
        put(w, Slot.PREP, 0.25)
    }

    private fun unknownWord(w: EnumMap<Slot, Double>, verbSeen: Boolean) {
        // Palavra fora do léxico (nome próprio, gíria): não bloqueia; oferece continuações neutras.
        put(w, Slot.PUNCT, 0.6)
        put(w, Slot.PREP, 0.35)
        put(w, Slot.PREP_DE, 0.35)
        put(w, Slot.CONTR, 0.35)
        put(w, Slot.CONJ, 0.4)
        put(w, Slot.ADV, 0.35)
        put(w, Slot.ADJ, 0.25)
        if (!verbSeen) put(w, Slot.VERB, 0.4)
    }

    private fun detectSubject(words: List<String>): Agreement? {
        var index = 0
        while (index < words.size) {
            val word = words[index]
            if (word == "a" && words.getOrNull(index + 1) == "gente") return Agreement(Person.P3S, null, Num.P)
            val forms = lexicon.lookup(word)
            forms.firstOrNull { it.pos == Pos.PRON }?.let { return Agreement(it.persons.first(), it.gender, it.number) }
            val verb = forms.firstOrNull { it.pos == Pos.VERB }
            if (verb != null && forms.none { it.pos in setOf(Pos.QW, Pos.NOUN, Pos.ART, Pos.PREP) }) {
                // Sem sujeito antes do verbo: a pessoa do verbo vale como sujeito ("Estou cansada").
                val person = verb.persons.singleOrNull() ?: return null
                return Agreement(person, null, person.number)
            }
            val determiner = forms.any { it.pos in setOf(Pos.ART, Pos.POSS, Pos.DEM) }
            if (determiner) {
                val noun = words.getOrNull(index + 1)?.let { lexicon.lookup(it).firstOrNull { f -> f.pos == Pos.NOUN } }
                if (noun != null) return Agreement(if (noun.number == Num.P) Person.P3P else Person.P3S, noun.gender, noun.number)
            }
            if (word !in TRANSPARENT && word != Text.COMMA && forms.none { it.pos in setOf(Pos.INTJ, Pos.ADV, Pos.QW) }) return null
            index++
        }
        return null
    }

    private fun detectQuestion(words: List<String>): Boolean {
        val first = words.first()
        if (isQuestionWord(first)) return true
        if (first == "tudo" && words.getOrNull(1) == "bem") return true
        if (first in QUESTION_VERBS) return true
        val second = words.getOrNull(1)
        return (first == "você" || first == "vocês") && (second in QUESTION_VERBS || second in CLITICS)
    }

    private fun isQuestionWord(word: String): Boolean = lexicon.lookup(word).any { it.pos == Pos.QW }

    private fun put(map: EnumMap<Slot, Double>, slot: Slot, value: Double) {
        map.merge(slot, value) { a, b -> maxOf(a, b) }
    }

    companion object {
        private val TRANSPARENT = setOf("não", "nunca", "me", "te", "lhe", "também", "já", "ainda", "só")
        private val CLITICS = setOf("me", "te", "lhe", "se")
        private val FUSABLE = setOf("de", "em", "por", "a")
        private val QUESTION_VERBS = setOf("pode", "posso", "podemos", "quer", "vai", "vamos", "está", "tem", "sabe", "gosta", "precisa")
        private val EXPRESSION_STATES = setOf(Pos.INTJ, Pos.ADV, Pos.LOC, Pos.PRON, Pos.NOUN, Pos.QW)
        private val COMMA_FORM = Form(Text.COMMA, Pos.CONJ, Text.COMMA, 0.0)
        private val LINKERS = setOf(Pos.ART, Pos.POSS, Pos.DEM, Pos.NUM, Pos.PREP, Pos.CONTR)
    }
}
