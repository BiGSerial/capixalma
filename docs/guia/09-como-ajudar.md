# 9. Como ajudar

[← 8. Compilar e outros idiomas](08-compilar-e-idiomas.md) · [Índice](README.md) · [10. Guia para agentes de IA →](10-guia-para-ia.md)

O Capixalma é feito por voluntários, para pessoas reais. Toda ajuda conta, inclusive de quem não programa.

## Sem programar

- **Use e conte como foi.** Quem convive com uma pessoa com ELA, Parkinson, AVC ou outra condição que afeta a fala pode relatar o que funciona e o que atrapalha, abrindo uma issue. **Não inclua** nomes, mensagens reais nem dados de saúde.
- **Fonoaudiólogos e profissionais de CAA:** revisem o vocabulário, as frases iniciais e a ergonomia (tamanho de alvos, cansaço, ordem das sugestões).
- **Frases de exemplo:** escreva frases sintéticas de conversa (inventadas, nunca reais) para o corpus-semente e os conjuntos de avaliação (`ml/benchmarks/`).
- **Tradução:** textos da interface e frases iniciais para outros idiomas ([página 8](08-compilar-e-idiomas.md#83-levar-o-capixalma-para-outro-idioma)).
- **Teste de voz:** ouça as vozes e diga quais soam naturais.
- **Divulgação:** o app é gratuito para sempre e só chega a quem precisa se alguém contar.

## Programando

1. Leia o [guia de contribuição](../../CONTRIBUTING.md), o [código de conduta](../../CODE_OF_CONDUCT.md) e as instruções em [AGENTS.md](../../AGENTS.md). Elas valem para pessoas e ferramentas.
2. Abra uma issue antes de mudanças grandes.
3. Trabalhe num fork e numa branch. Faça commits pequenos no padrão *conventional commits*.
4. Rode `./gradlew assembleDebug test lint` antes do PR e descreva os comandos e resultados reais.
5. Decisões de arquitetura viram ADR em `docs/adr/`.

### Onde mais precisamos

| Área | Exemplos |
|---|---|
| Acessibilidade | Varredura com acionador (switch), revisão com TalkBack, teclado físico ABNT2 com teclas mortas |
| Predição | Mais entradas no léxico, regras de gramática, testes com frases reais de CAA (sintéticas) |
| IA | Avaliação com mais rascunhos, modelos menores ou mais rápidos, redução de bateria |
| Idiomas | Estrutura para mais de um idioma no motor lexical |
| Distribuição | SBOM/SPDX, revisão de licenças, assinatura e publicação |

### Regras que não mudam

Uma contribuição é recusada se:

- exigir internet para a comunicação essencial;
- trouxer conta, anúncio, telemetria ou API paga;
- coletar ou registrar texto da pessoa sem consentimento;
- falar algo que a pessoa não confirmou;
- adicionar dependência com licença incompatível com GPL-3.0.

Falhas de segurança ou privacidade devem ser reportadas em privado ([SECURITY.md](../../SECURITY.md)).

---

[← 8. Compilar e outros idiomas](08-compilar-e-idiomas.md) · [Índice](README.md) · [10. Guia para agentes de IA →](10-guia-para-ia.md)
