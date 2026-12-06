package br.com.capixalma.core.data.db

/**
 * Frases genéricas, sem dados pessoais, preferindo construções neutras quanto a gênero.
 * O usuário ou cuidador pode editar, apagar e criar outras.
 */
internal object SeedPhrases {
    data class SeedCategory(val name: String, val phrases: List<String>)

    val categories: List<SeedCategory> = listOf(
        SeedCategory(
            "Conversa",
            listOf(
                "Oi, tudo bem?",
                "Espere um momento, estou escrevendo.",
                "Agradeço.",
                "Pode repetir, por favor?",
                "Não entendi.",
                "Vamos conversar.",
                "Tchau, até logo.",
            ),
        ),
        SeedCategory(
            "Humor",
            listOf(
                "Estou bem.",
                "Estou com sono.",
                "Hoje não estou bem.",
                "Isso foi engraçado!",
                "Estou feliz em te ver.",
                "Quero ficar um pouco em silêncio.",
            ),
        ),
        SeedCategory(
            "Necessidades",
            listOf(
                "Quero água.",
                "Estou com fome.",
                "Preciso ir ao banheiro.",
                "Preciso de ajuda.",
                "Quero descansar.",
                "Preciso do meu remédio.",
            ),
        ),
        SeedCategory(
            "Conforto",
            listOf(
                "Estou com dor.",
                "Estou com frio.",
                "Estou com calor.",
                "Mude minha posição, por favor.",
                "Apague a luz, por favor.",
                "Abaixe o volume, por favor.",
            ),
        ),
        SeedCategory(
            "Família",
            listOf(
                "Eu te amo.",
                "Sinto saudade.",
                "Quando vocês vão chegar?",
                "Me conte as novidades.",
                "Agradeço por você estar aqui.",
            ),
        ),
    )
}
