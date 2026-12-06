# 7. O que já fizemos

[← 6. Trabalhos de terceiros](06-terceiros.md) · [Índice](README.md) · [8. Compilar e outros idiomas →](08-compilar-e-idiomas.md)

Linha do tempo resumida. Os resultados em gráficos estão em [Benchmarks](../benchmarks.md). As datas são de 2026; os detalhes estão nos relatórios linkados.

| Etapa | O que foi feito | Resultado medido |
|---|---|---|
| **Sprint 000: fundação** | Projeto Android nativo (Kotlin, Compose), toolchain fixada, CI com build, testes e lint, verificação de dependências por hash, coleta do SM-P619 ([relatório](../sprint-000.md)) | Snapdragon 720G, Android 14, cerca de 3,4 GiB de RAM visível |
| **Sprint 001: comunicação essencial** | Compositor com desfazer, teclado próprio, frases e favoritos, rascunho que sobrevive ao fechamento, Sim/Não, Ampliar, chamada de atenção, Android TTS offline, vozes Piper verificadas ([relatório](../sprint-001.md)) | Fluxo ponta a ponta em modo avião |
| **Comunicação preditiva lexical** | Léxico autoral, gramática de concordância e regência, trigramas, aprendizado opcional, grade com posições fixas ([relatório](../predictive-communication-report.md)) | 63,5% menos ações em frases de teste; p50 12 ms no tablet |
| **Benchmark LLM, rodada 1** | Lexical × Qwen3-0.6B (base, instruct e com LoRA) em frases sintéticas ([relatório](../llm-benchmark-report.md)) | Com LoRA, 57,5% de economia contra 36,3% do lexical; o instruct foi descartado porque inventava pedidos de socorro |
| **Rodada 2** | Decodificação por ramos de custo fixo, filtro de contrato, GGUF quantizado, primeira medição no tablet | 0% de alertas após o filtro; memória de 717 MB, alta demais, então ainda não integrado |
| **Rodada 3** | Q4_0 com mmap, cache de prefixo, cache KV em 8 bits, vocabulário reduzido | 27 MB de memória própria; p95 0,9 s |
| **Protótipo no app** | Módulo `engine/llm` opcional, grade em duas fases, cancelamento nativo ([ADR 0009](../adr/0009-prototipo-frases-modelo-local.md)) | Frases p50 cerca de 1 s no tablet |
| **1º teste com o usuário** (05/12) | Sessão supervisionada; registro de toques só com contagens ([piloto](../llm-patient-pilot.md)) | 80% dos toques no teclado, 2,6 toques por palavra; faltavam vocabulário e correção |
| **Rodada pós-sessão** | Vocabulário VERO (10,5 milhões de formas), correção de grafia, completar sem acento, aprendizado sem erros, memória de conversa da IA, pré-cálculo do contexto | Correção em 1º lugar (qero → quero…); frases p50 0,78 s, p95 1,05 s |
| **Conectivos e contador** (06/12) | Lugar garantido para "de", "um", "do"…; ramos da IA reservados a conectivos; corte sem conectivo solto; contador de tokens na tela | "Eu vou precisar" → "de" entre as 3 primeiras sugestões |
| **Acesso com caneta** (06/12) | Primeira linha fixa de conectivos; frases e categorias sem deslizar (páginas com botões); ícones nos botões; robozinho animado onde a IA está criando; contador pequeno e de tamanho fixo | Linha de conectivos depois de "de" |
| **Gramática de junção** (06/12) | Regra única de palavras de ligação para o motor e a IA (nada de "de da", "o um", "de o"); linha de conectivos que some depois de artigo; IA sem ramos de conectivo depois de conectivo; modo teclado com caixa de texto maior e ferramentas em ícones | "Nós precisamos de" → "um · uma · uns · umas" |

## Próximos passos

- Novas sessões supervisionadas para medir se a IA reduz toques no uso real.
- Revisão humana do conjunto-semente; ampliar para cerca de 300 rascunhos de avaliação.
- Decidir sobre o filtro de alarme: hoje "ajuda" e "médico" são bloqueados nas frases da IA.
- Varredura com acionador (switch) e perfis de acesso (Sprint 003).
- ADR de distribuição e SBOM antes de qualquer publicação.

---

[← 6. Trabalhos de terceiros](06-terceiros.md) · [Índice](README.md) · [8. Compilar e outros idiomas →](08-compilar-e-idiomas.md)
