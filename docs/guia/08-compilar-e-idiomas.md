# 8. Compilar, rodar a IA e levar para outros idiomas

[← 7. O que já fizemos](07-historico.md) · [Índice](README.md) · [9. Como ajudar →](09-como-ajudar.md)

## 8.1 Compilar o aplicativo

Requisitos (detalhes em [development.md](../development.md)):

- JDK 21;
- Android SDK com `platforms;android-37.1` e build-tools 36 ou mais;
- Android Studio estável compatível com AGP 9.3.

No Linux/WSL2, mantenha o repositório no sistema de arquivos do Linux.

```bash
./gradlew assembleDebug test lint        # o mesmo que o CI roda (Definition of Done)
./gradlew assembleRelease && scripts/check-manifest-permissions.sh   # release sem permissões
./gradlew assembleProfile                # release otimizado assinado com chave debug, só para medir
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

No Windows, use `gradlew.bat` com os mesmos argumentos. Com WSL, o mais simples é usar o `adb.exe` do Windows ([development.md](../development.md#adb-a-partir-do-wsl)).

### Vozes Piper (opcional)

```bash
python3 -I scripts/voice_packages.py --out build/voice-packages --cache build/voice-cache
```

O script gera os `.zip` verificados. Copie-os para o tablet e instale em **Ajustes → Voz → Instalar pacote de voz…**.

## 8.2 Compilar com a IA (protótipo)

```bash
ml/device/build_llama_android.sh                    # clona o llama.cpp v1.1.1 em ml/vendor/ e compila (NDK 30.0.16248370, CMake 4.1.2)
./gradlew -Pcapixalma.llm=true :app:assembleProfile # inclui o módulo engine/llm (só debug/profile, só arm64)
adb install -r app/build/outputs/apk/profile/app-profile.apk
ml/device/install_llm_model.sh instalar             # copia o modelo .gguf para o tablet (ligar | desligar também)
```

**Gerar o modelo do zero.** Os scripts ficam em `ml/` e a ordem está em [ml/README.md](../../ml/README.md):

1. preparar o ambiente: `python -m venv ml/.venv` e `pip install -r ml/requirements.txt`;
2. baixar o modelo base: `fetch_models.py`;
3. ajuste fino: `train_lora.py`;
4. juntar o LoRA ao modelo base: `convert_gguf.sh`;
5. gerar o corpus sintético: `build_pt_corpus.py`;
6. reduzir o vocabulário: `trim_vocab.py`;
7. converter para GGUF e quantizar: `convert_trimmed.py` e `llama-quantize Q4_0`;
8. medir: `run_benchmark.py` e `ml/device/run_probe.sh`.

Os pesos e os resultados ficam fora do Git (`ml/models/`, `ml/runs/`).

**Vocabulário do motor lexical:**

```bash
python ml/scripts/expand_hunspell.py   # pt_BR.dic/.aff → ml/runs/vocab/ptbr-forms.txt
python ml/scripts/build_wordlist.py    # → pt-BR.words, pt-BR.dawg, NOTICE-vocabulario.txt
```

## 8.3 Levar o Capixalma para outro idioma

Hoje tudo é pt-BR. A arquitetura separa o que é do idioma, mas parte das regras está no código. Abaixo está o mapa completo do que precisa ser trocado. Contribuições para outros idiomas (inclusive outras variantes do português) são muito bem-vindas: abra uma issue antes, para combinarmos a estrutura.

### Passo 1: interface e teclado

| O quê | Onde |
|---|---|
| Textos da interface | `app/src/main/res/values/strings.xml`: crie `values-<idioma>/strings.xml` |
| Idiomas declarados | `app/src/main/res/xml/locales_config.xml` e `resourceConfigurations` em `app/build.gradle.kts` (hoje só `pt-rBR`) |
| Teclado (letras, acentos, ç) | `app/src/main/java/br/com/capixalma/ui/keyboard/Keyboard.kt` |
| Botões Sim/Não | `YES`/`NO` em `app/src/main/java/br/com/capixalma/ui/MainScreen.kt` |
| Frases iniciais | `core/data/src/main/kotlin/br/com/capixalma/core/data/db/SeedPhrases.kt` |
| Constantes de idioma | `LANGUAGE` em `CommunicationViewModel.kt` e `RulePredictionEngine.kt`; `Text.LOCALE`; `TextBoundaries.kt`; `DEFAULT_LANGUAGE` em `TtsSpeechEngine.kt` |

### Passo 2: voz

- **Android TTS:** basta haver uma voz offline do idioma no aparelho e trocar `DEFAULT_LANGUAGE`.
- **Piper:** acrescente vozes do idioma ao catálogo em `scripts/voice_packages.py` e regenere `VoiceCatalogData.kt` com `--catalog`. **Confira a licença de cada voz**: não aceitamos vozes não comerciais (NC).

### Passo 3: motor lexical (`engine/prediction`)

| Recurso | Como fazer para o novo idioma |
|---|---|
| `<idioma>.lex` | Léxico autoral no mesmo formato (`TIPO\|texto\|atributos\|peso`, ver cabeçalho de `pt-BR.lex`): pronomes, verbos com complementos, substantivos com gênero e número, artigos, preposições, contrações. Escreva à mão ou use fonte de licença compatível com GPL. |
| Morfologia | `Lexicon.kt` gera conjugações por terminação (-ar/-er/-ir) e o feminino por regra (-o → -a). Outro idioma precisa da própria implementação, ou de formas listadas explicitamente no `.lex`. |
| Gramática | `Grammar.kt`: lugares sintáticos esperados depois de cada classe, conjuntos `TRANSPARENT`, `CLITICS`, `FUSABLE`, `QUESTION_VERBS`, contrações e "a gente". `RulePredictionEngine.kt`: casos de "não", "de" e "em", e a concordância de gênero de quem fala. |
| `<idioma>.seed` | Algumas centenas de frases curtas do dia a dia, autorais. Delas saem os trigramas. |
| Dicionário | Um dicionário Hunspell livre do idioma (`.dic`/`.aff`). `expand_hunspell.py` cobre os recursos usados pelo pt_BR; confira os do novo dicionário. |
| `<idioma>.words` / `.dawg` | `build_wordlist.py` com `--forms`, `--corpora` e `--out`. Ajuste `PT_CHARS` (alfabeto) e `EXTRA`. Gere também o NOTICE com a licença do dicionário. |
| Contingência | `STARTERS` e `CONTINUATIONS` em `CompositePredictionEngine.kt` |

Os caminhos `pt-BR.*` estão em `Lexicon.kt`, `Ngrams.kt` e `Vocabulary.kt`. Para mais de um idioma, eles devem passar a depender da tag de idioma. Hoje o motor devolve vazio para qualquer tag diferente de `pt-BR`.

### Passo 4: IA (opcional)

| O quê | Onde |
|---|---|
| Prefixo do prompt (precisa ser igual no treino e no app) | `HEADER`/`LINE` em `ConversationMemory.kt` e `PREFIX` em `ml/aacbench/engines.py` |
| Dados de treino e avaliação sintéticos | `ml/benchmarks/` (esquema em `SCHEMA.md`, campo `locale`); validar com `validate_dataset.py` |
| Corpus sintético | `STARTERS`, `CONTEXTS`, `TOPICS` em `build_pt_corpus.py` |
| Redução de vocabulário | `PT_CHARS` em `trim_vocab.py`; formas do dicionário do novo idioma |
| Contrato | Em `NeuralContract.kt` e `ml/aacbench/metrics.py`: `ALARM` (palavras de socorro), `ROLE` (eco do prompt), `ENGLISH` (detector de "outro idioma", que deve virar o conjunto de idiomas indesejados) |
| Conectivos | `LINKER_WORDS` em `engine/llm/src/main/cpp/branch_first.h`; `DANGLING` em `NeuralContinuations.kt` e `ml/aacbench/engines.py` |
| Dados pessoais nos conjuntos | `PII_PATTERNS` em `ml/aacbench/data.py` (por exemplo, o CPF é brasileiro) |

Depois de treinar e reduzir, rode o benchmark ([página 4](04-ia-embarcada.md)). A regra do projeto: a IA só fica se superar o motor lexical sem aumentar os alertas do contrato.

---

[← 7. O que já fizemos](07-historico.md) · [Índice](README.md) · [9. Como ajudar →](09-como-ajudar.md)
