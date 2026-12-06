# 10. Guia para agentes de IA

[← 9. Como ajudar](09-como-ajudar.md) · [Índice](README.md)

Esta página é para **assistentes de IA de programação** (e para quem está chegando ao código). Ela resume o que o Capixalma é, como o código está organizado, como os dados fluem, o que nunca pode ser quebrado e onde mexer para cada tipo de mudança. As regras de trabalho obrigatórias estão em [AGENTS.md](../../AGENTS.md): leia antes de alterar qualquer coisa.

## 10.1 Em uma frase

App Android nativo (Kotlin + Jetpack Compose), **offline**, de comunicação aumentativa e alternativa em **pt-BR**: a pessoa monta uma mensagem tocando em sugestões ou no teclado, e o tablet fala por ela. O usuário real tem doença neurodegenerativa e usa caneta capacitiva num Samsung SM-P619.

## 10.2 Regras que nunca podem ser quebradas

| Regra | Por quê | Onde é garantida |
|---|---|---|
| **Nada é falado sem o toque em "Falar"** (exceto Sim/Não e, se a pessoa ativar, frases prontas) | Fala é a voz da pessoa; falar algo que ela não confirmou é falar por ela | `CommunicationViewModel`; testes `PredictionViewModelTest`, `PredictiveScreenTest` |
| **Nenhuma sugestão altera texto confirmado** | O texto é da pessoa | `NeuralContract` (`altera_texto_confirmado`); `replacementRange` só cobre o prefixo em edição ou a preposição a contrair |
| **Sem internet, câmera, microfone, conta, anúncio, telemetria ou API paga** | Privacidade e gratuidade | `scripts/check-manifest-permissions.sh` no CI |
| **Nada de texto do usuário em logs** | Privacidade | `toString()` sem texto em `PredictionRequest`, `Suggestion`, `SequenceKey` (testado) |
| **A comunicação básica nunca depende de um motor funcionar** | É a única voz da pessoa | `CompositePredictionEngine` (orçamento de 400 ms e contingência estática); a voz Piper cai no Android TTS |
| **A IA nunca inventa alarme, nome, número ou contato** | Um pedido de socorro inventado é perigoso | `NeuralContract` |
| **Sugestões respeitam a gramática de junção do português** | "de da", "o um" desperdiçam espaço e confundem | `Junction.kt`, usado no motor lexical e no `NeuralContract` |
| **Alvos ≥ 48 dp, posições estáveis, sem gestos de deslizar** | Tremor, caneta capacitiva, pouco movimento | `SuggestionSlots`, `MinTarget`, paginação com botões em `PhrasePanel` |
| **Pesos de modelo nunca no APK nem no Git** | Tamanho e licença | `.gitignore`; instalação à parte (`ml/device/install_llm_model.sh`) |

Regras de Git do projeto: commits convencionais, **sem coautoria ou crédito de IA** (`Co-authored-by`, nomes de ferramentas), sem alterar a identidade Git, sem merge em `main`, sem push ou release sem autorização do mantenedor.

## 10.3 Módulos

```
app/                 Interface (Compose), ViewModel, injeção manual (AppContainer)
core/domain/         Kotlin puro: contratos e regras sem Android
core/data/           Room (rascunho, frases, aprendizado) e DataStore (ajustes)
engine/prediction/   Motor de sugestões lexical + filtros da IA (Kotlin puro)
engine/speech/       Android TTS
engine/piper/        Voz neural Piper (sherpa-onnx), pacotes verificados por SHA-256
engine/llm/          IA local (llama.cpp via JNI) — opcional, só com -Pcapixalma.llm=true
ml/                  Python e scripts: dados sintéticos, treino LoRA, benchmark, sonda no aparelho
scripts/             Auditoria de permissões, geração de pacotes de voz
docs/                Guia (esta pasta), ADRs, relatórios, roadmap
```

Dependências: `app` → `core:*`, `engine:*`. `engine:prediction` → `core:domain`. `core:domain` não depende de nada Android. `engine:llm` entra só quando a propriedade `capixalma.llm=true` é passada ao Gradle.

## 10.4 Arquivos-chave

| Arquivo | Papel |
|---|---|
| `core/domain/.../prediction/PredictionEngine.kt` | Contrato `PredictionEngine`, `PredictionRequest`, `PredictionContext` (inclui `connectorSlots`), `Suggestion`, `EngineActivity` (contador da IA) |
| `core/domain/.../prediction/SuggestionSlots.kt` | Grade com posições fixas: o que já está na tela não muda de lugar |
| `core/domain/.../editor/EditorState.kt` | Texto, cursor, seleção, desfazer/refazer (imutável) |
| `core/domain/.../settings/UserSettings.kt` | Todos os ajustes e seus padrões |
| `app/.../communication/CommunicationViewModel.kt` | Coração do app: edição, pedidos de sugestão em duas fases (lexical e depois IA), fala, frases, chamada de atenção |
| `app/.../AppContainer.kt` | Monta os motores e repositórios (DI manual) |
| `app/.../ui/MainScreen.kt` | Layout principal (paisagem: escrita 60% / frases 40%), ferramentas, teclado |
| `app/.../ui/prediction/PredictiveBoard.kt` | Grade de sugestões, robozinho da IA (`AiThinkingCell`), contador (`AiActivityLine`) |
| `app/.../ui/phrases/PhrasePanel.kt` | Sim/Não, categorias e frases paginadas (sem rolagem) |
| `app/.../ui/components/Buttons.kt` | `BigButton` (ícone, rótulo, `iconOnly`) |
| `engine/prediction/.../RulePredictionEngine.kt` | Motor lexical: lugares gramaticais, n-gramas, aprendizado, correção, linha de conectivos |
| `engine/prediction/.../Grammar.kt` | Que classe de palavra se espera depois da frase atual (lugares e pesos) |
| `engine/prediction/.../Junction.kt` | Junção entre palavras de ligação (preposição, artigo, contração, possessivo, demonstrativo) |
| `engine/prediction/.../Lexicon.kt`, `Ngrams.kt`, `Vocabulary.kt` | Léxico autoral, trigramas do corpus-semente, vocabulário VERO (DAWG) |
| `engine/prediction/.../CompositePredictionEngine.kt` | Orquestra primário, IA e contingência, com orçamentos de tempo |
| `engine/prediction/.../neural/NeuralContract.kt` | Filtro obrigatório de toda frase da IA |
| `engine/prediction/.../neural/NeuralContinuations.kt` | Corta e transforma a saída da IA em sugestões |
| `engine/prediction/.../neural/ConversationMemory.kt` | Monta o prompt (prefixo fixo + mensagens aprendidas + rascunho) |
| `engine/llm/src/main/cpp/capixalma_llm.cpp` | Decodificação por ramos, cache de prefixo, cancelamento, progresso |
| `engine/llm/src/main/cpp/branch_first.h` | Escolha dos primeiros tokens dos ramos (reserva de conectivos) |
| `engine/prediction/src/main/resources/.../pt-BR.*` | `.lex` (léxico), `.seed` (corpus), `.words`/`.dawg` (vocabulário) |
| `ml/aacbench/metrics.py` | Mesmo contrato do `NeuralContract`, em Python, para o benchmark |

## 10.5 Fluxo de uma sugestão

1. A pessoa toca numa sugestão ou tecla → `CommunicationViewModel` atualiza o `EditorState` e salva o rascunho (300 ms depois).
2. Um `PredictionRequest` (texto, cursor, revisão, limite, contexto) vai para o `CompositePredictionEngine`.
3. O `RulePredictionEngine` responde em milissegundos:
   1. `Text.analyze` separa as palavras da frase atual e o prefixo em digitação;
   2. `Grammar.analyze` define os lugares esperados (verbo, artigo, nome…) e seus pesos;
   3. cada forma do léxico recebe pontuação de gramática + trigramas + aprendizado; `Junction` descarta junções inválidas;
   4. prefixo digitado: completar (inclusive sem acento) e correção de grafia;
   5. linha de conectivos (`connectorSlots`), diversificação e pontuação.
4. A grade aparece com as posições da IA reservadas (robozinho).
5. 150 ms depois, se a IA estiver instalada: `ConversationMemory` monta o prompt → `LlmPrediction` chama o nativo → 6 ramos de até 8 tokens → `NeuralContinuations` corta → `NeuralContract` filtra → as frases ocupam no máximo metade das posições livres.
6. Resultado de revisão antiga é descartado; digitar de novo cancela o nativo.

## 10.6 Comandos

```bash
git pull --ff-only                                    # sempre antes de começar e antes de commitar
./gradlew assembleDebug test lint                     # Definition of Done (o mesmo que o CI)
./gradlew :engine:prediction:test                     # só o motor (rápido)
./gradlew -Pcapixalma.llm=true :app:assembleProfile :app:lintProfile   # build com a IA
scripts/check-manifest-permissions.sh                 # nenhuma permissão perigosa
```

No WSL, o ADB é o do Windows (`adb.exe`, ver [development.md](../development.md)). Os testes instrumentados exigem a tela do tablet desbloqueada; **nunca contorne o bloqueio de tela**. Mantenha o modo avião ligado e restaure qualquer ajuste do aparelho que alterar.

## 10.7 Onde mexer

| Quero… | Mexa em | E teste em |
|---|---|---|
| Ajustar ordem ou regras de sugestão | `RulePredictionEngine.kt`, `Grammar.kt` | `RulePredictionEngineTest`, `PredictionViewModelTest` |
| Proibir/permitir uma sequência de palavras de ligação | `Junction.kt` **e** `ml/aacbench/metrics.py` | `JunctionTest` |
| Acrescentar palavras ou expressões | `pt-BR.lex` (formato no cabeçalho), `pt-BR.seed` | `RulePredictionEngineTest` |
| Mudar o filtro da IA | `NeuralContract.kt` **e** `ml/aacbench/metrics.py` (precisam ficar iguais) | `NeuralContinuationsTest` |
| Mudar o prompt da IA | `ConversationMemory.kt` **e** `ml/aacbench/engines.py` (o modelo foi treinado com esse prefixo) | `ConversationMemoryTest`, benchmark |
| Mudar a decodificação nativa | `capixalma_llm.cpp`, `branch_first.h`; refletir em `ml/device/probe/probe.cpp` | sonda no aparelho (`ml/device/run_probe.sh`) |
| Novo ajuste do usuário | `UserSettings.kt`, `DataStoreSettingsRepository.kt`, `SettingsScreen.kt`, `strings.xml` | `DataStoreSettingsRepositoryTest`, `UserSettingsTest` |
| Layout e botões | `MainScreen.kt`, `PredictiveBoard.kt`, `PhrasePanel.kt`, `Buttons.kt` | `MainScreenTest`, `PredictiveScreenTest` (instrumentados) |
| Textos da interface | `app/src/main/res/values/strings.xml` (nunca texto fixo no código) | lint |
| Voz | `engine/speech`, `engine/piper`, `app/.../speech/SpeechRouter.kt` | `SpeechRouterTest`, `VoiceConcurrencyTest` |

## 10.8 Armadilhas conhecidas

- **Prefixo do prompt:** se mudar só no app, o modelo deixa de reconhecer o formato em que foi treinado.
- **Duas cópias do contrato** (Kotlin e Python): mudar uma sem a outra torna o benchmark enganoso.
- **`connectorSlots`:** ids da linha de conectivos começam com `k:`; o ViewModel só reserva a linha se o motor devolver conectivos.
- **Contrações** (`f:`) substituem a preposição anterior (`replacementRange`), não são inseridas depois dela.
- **Tamanho do texto** é aplicado por `Density.fontScale` (Theme.kt); o contador da IA fixa `fontScale = 1` de propósito.
- **Metas não são medições:** não declare desempenho ou teste físico sem ter medido; registre comando e resultado.
- **Dados pessoais:** o registro de uso (`UsageRecorder`) guarda só contagens; `ml/runs/` fica fora do Git e deve ser apagado depois da análise. Não leia o conteúdo aprendido nem dados pessoais do usuário.

## 10.9 Para entender mais

[ADRs](../adr/) (por que cada decisão foi tomada), [arquitetura](../architecture.md), [requisitos](../requirements.md), [página 3: sugestões](03-predicao.md), [página 4: IA](04-ia-embarcada.md), [página 5: dados](05-dados-e-privacidade.md), [página 8: compilar e idiomas](08-compilar-e-idiomas.md).

---

[← 9. Como ajudar](09-como-ajudar.md) · [Índice](README.md)
