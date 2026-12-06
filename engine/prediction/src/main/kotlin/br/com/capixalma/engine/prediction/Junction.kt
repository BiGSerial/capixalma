package br.com.capixalma.engine.prediction

/**
 * Gramática de junção entre palavras de ligação do português (classes fechadas): diz se uma
 * palavra pode vir logo depois de outra. Vale para o motor lexical e para o filtro das frases
 * do modelo local, para que nenhum dos dois proponha "de da", "o um", "do de" ou "de o".
 *
 * Regras (só palavras de ligação; qualquer outra combinação é livre):
 * - depois de preposição não vem preposição nem contração ("de para", "de da");
 * - "de", "em", "por" e "a" com artigo definido ou demonstrativo contraem ("de o" → "do",
 *   "em esse" → "nesse"); as outras preposições aceitam ("com o", "para a");
 * - depois de artigo ou contração vem nome, adjetivo, número ou possessivo ("o meu", "da minha"),
 *   nunca outro artigo, preposição, contração ou demonstrativo ("o de", "do um");
 * - depois de possessivo não vem artigo, preposição, contração, possessivo nem demonstrativo;
 * - demonstrativo aceita possessivo ("esse meu"), não artigo nem preposição.
 *
 * "a" é artigo e preposição: vale a regra mais permissiva das duas ("a um", "a minha").
 */
internal object Junction {
    enum class Kind { PREP, FUSING_PREP, DEF_ART, INDEF_ART, CONTR, POSS, DEM, A }

    private val KINDS: Map<String, Kind> = buildMap {
        listOf("com", "para", "pra", "sem", "até", "sobre", "entre", "contra", "desde", "após", "perante").forEach { put(it, Kind.PREP) }
        listOf("de", "em", "por").forEach { put(it, Kind.FUSING_PREP) }
        put("a", Kind.A)
        listOf("o", "os", "as").forEach { put(it, Kind.DEF_ART) }
        listOf("um", "uma", "uns", "umas").forEach { put(it, Kind.INDEF_ART) }
        listOf(
            "do", "da", "dos", "das", "no", "na", "nos", "nas", "ao", "aos", "à", "às",
            "pelo", "pela", "pelos", "pelas", "pro", "pra", "pros", "pras",
            "dum", "duma", "duns", "dumas", "num", "numa", "nuns", "numas",
            "deste", "desta", "destes", "destas", "desse", "dessa", "desses", "dessas",
            "daquele", "daquela", "daqueles", "daquelas", "neste", "nesta", "nestes", "nestas",
            "nesse", "nessa", "nesses", "nessas", "naquele", "naquela", "naqueles", "naquelas",
            "àquele", "àquela", "àqueles", "àquelas",
        ).forEach { putIfAbsent(it, Kind.CONTR) }
        listOf(
            "meu", "minha", "meus", "minhas", "teu", "tua", "teus", "tuas", "seu", "sua", "seus", "suas",
            "nosso", "nossa", "nossos", "nossas", "vosso", "vossa", "vossos", "vossas",
        ).forEach { put(it, Kind.POSS) }
        listOf("este", "esta", "estes", "estas", "esse", "essa", "esses", "essas", "aquele", "aquela", "aqueles", "aquelas")
            .forEach { put(it, Kind.DEM) }
    }

    fun kind(word: String): Kind? = KINDS[word.lowercase().trim { !it.isLetter() }]

    /** Palavra de ligação: preposição, artigo, contração, possessivo ou demonstrativo. */
    fun isLinking(word: String): Boolean = kind(word) != null

    /** [next] pode vir logo depois de [previous]? Palavras que não são de ligação são livres. */
    fun allows(previous: String?, next: String): Boolean {
        val p = previous?.let(::kind) ?: return true
        val n = kind(next) ?: return true
        return when (p) {
            Kind.PREP -> n == Kind.DEF_ART || n == Kind.INDEF_ART || n == Kind.POSS || n == Kind.DEM || n == Kind.A
            Kind.FUSING_PREP -> n == Kind.INDEF_ART || n == Kind.POSS
            Kind.A -> n == Kind.INDEF_ART || n == Kind.POSS
            Kind.DEF_ART, Kind.INDEF_ART, Kind.CONTR -> n == Kind.POSS
            Kind.POSS -> false
            Kind.DEM -> n == Kind.POSS
        }
    }

    /** Todas as junções de [words] (com [previous] antes da primeira) são válidas? */
    fun allowsSequence(previous: String?, words: List<String>): Boolean {
        var prev = previous
        for (w in words) {
            if (!allows(prev, w)) return false
            // Pontuação encerra a junção: "de, o" não é junção.
            prev = if (w.lastOrNull()?.isLetter() == false) null else w
        }
        return true
    }
}
