# ADR 0008 — Comunicação preditiva offline
Status: proposta para revisão do mantenedor. Data: 2026-12-05. Implementa `docs/roadmap/predictive-communication.md` (Issue #3). Evolui o ADR 0003 (contratos de predição e entrada).

## Contexto
A especificação pede que montar frases por sugestões seja a forma principal de comunicação, com o teclado como alternativa. A predição precisa funcionar offline, ser determinística, ficar separada da UI e da voz, permitir trocar o motor por inferência local no futuro e servir também a switch e rastreamento ocular. Requisitos que não podem ser violados: nenhuma sugestão fala sozinha, texto confirmado nunca é alterado em silêncio, e a comunicação básica continua mesmo se a predição falhar.

## Decisões

### Contratos (`:core:domain`)
- `PredictionRequest` ganha `context: PredictionContext`, com `speakerGender` (`UNSPECIFIED`/`FEMININE`/`MASCULINE`), `capitalizeSentenceStart` e `usePersonal`. O `toString()` não inclui o texto.
- `Suggestion` ganha `kind: SuggestionKind` (palavra, pronome, verbo, artigo, preposição, contração, substantivo, adjetivo, expressão, frase, pontuação). `SuggestionSource` ganha `PHRASE`, `PERSONAL`, `NEURAL` e `FALLBACK`. Os ids são estáveis entre chamadas: `w:` para palavras, `p:` para pontuação.
- `EditorState.applySuggestion(start, end, value, punctuation, expectedRevision)` aplica uma sugestão:
  - rejeita revisão obsoleta, intervalo inválido e texto vazio;
  - ajusta espaços (a pontuação gruda na palavra anterior);
  - cria uma etapa própria de desfazer.
  
  `deleteWordBackward()` apaga a última palavra.
- `SuggestionSlots.assign` distribui as sugestões em **posições fixas**:
  - quem continua válido fica onde estava;
  - os novos candidatos ocupam as posições livres;
  - posições sem candidato ficam vazias, em vez de puxar os outros alvos.
  
  Os alvos têm id `prediction.slot.N`.
- `ActivationGuard` protege contra acionamento acidental, seja qual for o meio (toque, switch, olhar). Repetir o mesmo alvo em menos de 250 ms é ignorado. Ações protegidas (Apagar tudo) são ignoradas até 700 ms depois de outra escolha.
- Aprendizado: `LanguageLearner` (`learn`, `forget`, `size`) e `LearningRepository` (`load`, `record`, `clear`) com `SequenceKey(context, next)`.
- Preferências (`UserSettings`):
  - `inputMode`: `PREDICTIVE` (padrão) ou `KEYBOARD`;
  - `suggestionCount`: 6, 9, 12 (padrão) ou 16 posições;
  - `speakerGender`;
  - `learningEnabled`: `false` por padrão.

### Motor (`:engine:prediction`, Kotlin/JVM puro)
O motor tem camadas separadas e substituíveis:
1. **Léxico versionado** (`pt-BR.lex`, formato 1, versão `2026.12.0`). Arquivo texto `TIPO|texto|atributos|peso` com cerca de 490 entradas autorais.
   - A morfologia regular gera as formas: presente, imperfeito, perfeito e condicional; plural e feminino; exceções declaradas no próprio léxico. Resultado: cerca de 2.170 formas.
   - Cada entrada tem atributos de gênero, número e pessoa, complemento do verbo (`comp=INF,NP,DE,LOC,DIR…`), contrações (`em+a=na`) e classes semânticas simples (`cls`/`sem`, por exemplo `beber` prefere `drink`).
2. **Regras morfossintáticas** (`Grammar`). Analisam a frase atual (sujeito, verbo, negação, pronome oblíquo, pergunta, sintagma nominal) e produzem pesos por categoria esperada. Exemplos: depois de "Eu" vem verbo na 1ª pessoa; depois de "um" vem substantivo masculino singular; depois de "em", a contração substitui a preposição.
3. **Ranking estatístico** (`NgramModel`). Trigramas com backoff para bigramas, a partir de um corpus semente autoral (`pt-BR.seed`, cerca de 200 frases genéricas).
4. **Modelo pessoal** (`PersonalModel`). Usa frequência e recência (meia-vida de 30 dias) das sequências de frases que o usuário **mandou falar**. Só atua com `learningEnabled` e `usePersonal`.
5. **Diversidade**. No máximo 2 formas do mesmo lema e no máximo 60% de uma mesma categoria. Sugestões com pontuação abaixo de 0,2 são descartadas (melhor uma posição vazia que ruído).

A pontuação (`?`, `.`, `!`, `,`) é sempre devolvida à parte, e `?` recebe reforço em perguntas.

`CompositePredictionEngine` orquestra os motores:
- o motor principal tem orçamento de 400 ms;
- motores adicionais (`Augmenter`, como uma futura inferência local) têm peso e orçamento próprios e são ignorados se atrasarem;
- `StaticPredictionEngine` é a contingência sem léxico, usada em caso de falha ou atraso.

### Interface e fluxo (`:app`)
- O ViewModel recalcula as sugestões a cada edição, fora da thread principal, com `collectLatest`: um pedido novo cancela o anterior. Resultados de revisões antigas são descartados.
- Com texto selecionado, não há sugestões, para não substituir a seleção por engano.
- Quando o aquecimento do motor termina, a tela atual é recalculada. Antes disso, quem responde é a contingência.
- O modo Sugestões (principal) tem:
  - grade fixa (colunas × linhas definidas pela quantidade escolhida);
  - linha fixa de pontuação com a pontuação recomendada destacada, sem mudar de lugar;
  - ferramentas Apagar palavra, Desfazer, Refazer e Teclado.
- O modo Teclado mantém o teclado e as ferramentas de edição, com uma faixa de 4 sugestões e o botão Sugestões.
- O rascunho é o mesmo nos dois modos.
- Falar, Parar, Apagar tudo, Sim/Não e o painel de frases (urgentes, sem predição) ficam sempre visíveis.
- Escolher uma sugestão **nunca fala**. A fala continua exigindo "Falar" (`InputAction.Speak`), como no ADR 0003.
- `onInput(InputAction)` é a porta para adaptadores:
  - `Select(targetId)` aceita `prediction.slot.N`, `punctuation.?` e `action.*` (`Targets`);
  - Insert, Delete, Speak e Stop são mapeados diretamente.
  
  Um rastreador ocular ou switch futuro só precisa emitir essas ações.
- O cálculo de alvos mantém o mínimo de 48 dp e reduz até o tamanho preferido caber na tela.

### Aprendizado pessoal (`:core:data`)
- Room v2 adiciona a tabela `learned_sequence(context, next, count, last_used)` com `AutoMigration(1→2)`. Só cria a tabela; frases e rascunho ficam intactos. O teste instrumentado valida a migração com dados.
- O histórico é limitado a 20.000 sequências: as menos recentes saem primeiro.
- O aprendizado só acontece com o opt-in ligado e só a partir do que foi **falado**. Sugestões escolhidas e não faladas não contam.
- Nos ajustes há o contador de sequências e "Apagar o que foi aprendido" (com confirmação, porque é irreversível). Desligar o aprendizado para de usar e de gravar, mas não apaga.
- O banco continua sem backup (`allowBackup=false`). Nenhum texto vai para logs: só métricas numéricas (`prediction_latency`, `prediction_warmup`, `prediction_fallback=<motivo>`).

### Apagar tudo sem diálogo
O mantenedor retirou a confirmação de Apagar tudo (ADR 0006). A especificação pede proteção contra acionamento acidental. As duas coisas ficam conciliadas assim: o `ActivationGuard` ignora Apagar tudo logo após outra escolha (escorregão de dedo ou olhar), e Desfazer recupera o texto.

## Alternativas consideradas
- **SymSpell/Hunspell**: resolvem correção ortográfica, não predição da próxima palavra com concordância. Podem entrar depois como camada de correção do prefixo digitado.
- **KenLM ou n-gramas de corpus grande** (Wikipedia, OpenSubtitles): esbarram em licenças incompatíveis ou de atribuição complexa e em tamanho. Também têm um viés de texto escrito, enquanto a comunicação aqui é falada e curta. O corpus semente autoral é pequeno, mas tem licença limpa. O formato admite trocar por outro corpus auditado.
- **Modelo de linguagem local** (Gemma 3 270M, Qwen 0.5B): fica como `Augmenter` futuro (`SuggestionSource.NEURAL`), com orçamento próprio e sem bloquear o motor determinístico. Precisa de PoC de memória e latência no SM-P619 e de auditoria de licença (docs/architecture.md, Fase 2).
- **Predizer frases inteiras só por modelo**: rejeitado como base. É pouco previsível, difícil de testar e mudaria o texto de forma opaca.

## Origem e licença dos dados
`pt-BR.lex`, `pt-BR.seed` e `eval-pt-BR.txt` foram escritos para o Capixalma, sem cópia de corpora ou dicionários de terceiros, e são distribuídos sob GPL-3.0-or-later como o restante do projeto. Não contêm dados pessoais. Nenhuma dependência nova foi adicionada: o módulo usa só Kotlin stdlib e coroutines, já auditadas.

## Riscos e limitações
- O léxico de cerca de 2.200 formas cobre conversa cotidiana e saúde básica. Palavras fora dele só aparecem pelo teclado ou, com o opt-in ligado, pelo aprendizado.
- As regras são heurísticas: concordância e regência erram em construções menos comuns. Isso não bloqueia nada, porque o teclado e as outras sugestões seguem disponíveis.
- As métricas de economia vêm de 30 frases de avaliação autorais (ver o relatório). Ainda **não** há validação com usuário real, switch físico ou rastreamento ocular.
- Na partida a frio do app, o aquecimento leva de 1 a 3 s no SM-P619. Nesse intervalo responde a contingência estática; depois, a tela é recalculada.

## Consequências
- Novo módulo `:engine:prediction` e schema Room 2 (`core/data/schemas/.../2.json`).
- `docs/architecture.md` (Predição/Persistência) e o ADR 0003 apontam para este ADR.
- Medições e comandos estão em `docs/predictive-communication-report.md`.
