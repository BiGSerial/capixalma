# Comunicação preditiva — relatório de implementação e medições
Data: 2026-12-05. Branch: `feature/predictive-communication`. Especificação: `docs/roadmap/predictive-communication.md` (Issue #3). Decisões: ADR 0008.

Todos os números abaixo são **medidos**. As metas aparecem separadas, entre parênteses.

## O que foi entregue
- `:engine:prediction`: motor determinístico offline com quatro partes — léxico versionado, regras morfossintáticas, n-gramas e modelo pessoal opt-in. Inclui também a orquestração com contingência e os pontos de extensão para inferência local.
- `:core:domain`: contratos estendidos (contexto, tipo de sugestão, aprendizado), aplicação segura de sugestões, posições estáveis e proteção contra acionamento acidental.
- `:core:data`: Room v2 com migração automática testada e repositório de aprendizado. No DataStore, as preferências de modo, quantidade de sugestões, gênero de quem fala e aprendizado.
- `:app`:
  - modo Sugestões como principal: grade fixa, pontuação, Apagar palavra, Desfazer/Refazer e alternância com o Teclado;
  - faixa de sugestões no modo Teclado;
  - seção "Sugestões" nos ajustes;
  - `onInput(InputAction)` com ids estáveis para switch e olhar.

## Critérios de aceite
| Critério | Situação | Evidência |
|---|---|---|
| Montar "Eu gostaria de beber um copo de água.", "Estou com dor na cabeça." e "Você pode me ajudar?" sem teclado | ✅ | `RulePredictionEngineTest` (JVM); `PredictiveScreenTest` no SM-P619 (as duas primeiras pela UI) |
| Negação, perguntas, plural, gênero, contrações e frase não prevista | ✅ | `RulePredictionEngineTest` (14 testes) |
| Trocar de modo e desfazer sem perder texto | ✅ | `PredictionViewModelTest`, `PredictiveScreenTest` |
| Nenhuma sugestão dispara fala | ✅ | `PredictionViewModelTest`, `PredictiveScreenTest` (`spoken` vazio até tocar Falar) |
| Funciona em modo avião e sem histórico | ✅ | Testes instrumentados e benchmark rodados no SM-P619 com modo avião ligado. O aprendizado vem desligado por padrão |
| Comunicação básica se o motor falhar | ✅ | `CompositePredictionEngineTest` (falha e atraso caem na contingência); `PredictionViewModelTest` (falha não bloqueia teclado nem fala) |
| Persistir, desligar e apagar o aprendizado | ✅ | `PersonalModelTest` (7), `DatabaseTest` (migração 1→2 e repositório) no SM-P619 |
| Sem texto pessoal em logs | ✅ | `toString()` de `PredictionRequest`, `Suggestion` e `SequenceKey` sem texto (teste). Os logs só têm números e motivos |
| Navegação por foco, estabilidade de alvos, rotação e tamanhos de tela | ✅ parcial | Alvos ≥ 48 dp e posições fixas depois de uma escolha (`PredictiveScreenTest`). Retrato e paisagem inspecionados no SM-P619. Navegação por switch físico **não** testada (sem hardware) |
| Ações por frase × teclado, taxa de sugestões úteis | ✅ | Ver "Eficiência" |
| Latência p50/p95 e memória no tablet | ✅ | Ver "Desempenho" |

## Eficiência (JVM, determinístico)
`PredictionEvaluationTest` usa 30 frases autorais **fora** do corpus semente (`eval-pt-BR.txt`) e 12 posições. Ele simula quem escolhe a sugestão certa quando ela aparece e, quando não aparece, digita letra por letra até ela surgir.
- Ações com predição: **249**. Só com teclado: **683**. Economia de **63,5%**.
- Ações por frase: **8,30** com predição, **22,77** só com teclado.
- Sugestões úteis (palavra certa disponível sem digitar): **132/160 = 82,5%**.

Limitação: as frases de avaliação foram escritas pela mesma equipe que escreveu o léxico. Os números indicam cobertura do vocabulário cotidiano, não o uso real.

## Desempenho no SM-P619 (Android 14, arm64-v8a, modo avião)
`PredictionBenchmarkTest` usa 10 frases e 104 prefixos (fronteiras de palavra e prefixos parciais) × 5 repetições = 520 amostras, depois de aquecer o JIT. Duas execuções:

| Execução | p50 | p95 | p99 | máx |
|---|---|---|---|---|
| 1 | 11,7 ms | 20,5 ms | 22,4 ms | 24,1 ms |
| 2 | 12,2 ms | 20,1 ms | 22,5 ms | 24,4 ms |

Metas: p95 < 200 ms (especificação) e ≤ 100 ms (docs/architecture.md).

- **Aquecimento** (carregar léxico e corpus): de 0,38 a 1,0 s isolado; de 1,0 a 3,3 s na partida a frio do app, concorrendo com a inicialização de voz (logcat `prediction_warmup`). Nesse intervalo, o primeiro pedido estoura o orçamento de 400 ms e cai na contingência (`prediction_fallback=primary_timeout`). A tela é recalculada quando o motor fica pronto.
- **Memória**: o motor retém cerca de 1,2 MB de heap (medido na JVM). No tablet, o PSS do processo sobe de 2,0 a 3,3 MB depois de GC. O PSS total do app em uso foi de 218 MB, incluindo Compose, Android TTS e demais componentes. Meta da arquitetura: ≤ 300 MB para o núcleo.
- Latência JVM no desktop (referência, não é o alvo): p50 0,6 ms e p95 1,0 ms.

## Testes
| Módulo | Testes (JVM) |
|---|---|
| `:core:domain` | 44 (11 novos em `PredictiveEditingTest`) |
| `:engine:prediction` | 32 (regras 14, pessoal 7, composição 5, léxico 5, avaliação 1) |
| `:core:data` | 5 (2 novos de preferências) |
| `:app` | 31 (9 novos em `PredictionViewModelTest`) |
| `:engine:speech`, `:engine:piper` | 13 + 17 (inalterados) |

Instrumentados no SM-P619:
- `PredictiveScreenTest`: 3;
- `MainScreenTest`: 5 (ajustado para o modo Teclado);
- `AppLaunchTest`: 1;
- `:core:data` `DatabaseTest`: 8, com a migração 1→2;
- `PredictionBenchmarkTest`: 1.

## Comandos
```bash
./gradlew assembleDebug test lint assembleDebugAndroidTest assembleRelease   # CI local: BUILD SUCCESSFUL
scripts/check-manifest-permissions.sh                                       # sem INTERNET/câmera/microfone
./gradlew :engine:prediction:test                                           # gera build/reports/prediction-eval.txt
# No aparelho (WSL → adb.exe do Windows):
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e class br.com.capixalma.PredictionBenchmarkTest br.com.capixalma.debug.test/androidx.test.runner.AndroidJUnitRunner
adb shell cat /sdcard/Android/data/br.com.capixalma.debug/files/bench/prediction.json
```
Os testes instrumentados exigem tela desbloqueada. Com o aparelho bloqueado, falham com "No compose hierarchies found". Depois de rodar, os pacotes de teste foram desinstalados. A rotação foi alterada para a captura em retrato e restaurada (`accelerometer_rotation=1`, `user_rotation=0`). O modo avião já estava ligado e assim ficou.

## Pendências e limitações
- **Não houve validação com usuário real** nem com switch ou rastreador ocular físico. Os contratos (`onInput`, ids estáveis, `ActivationGuard`) estão prontos, mas nenhum adaptador foi implementado.
- O léxico (cerca de 490 entradas, 2.170 formas) e o corpus semente (199 frases) são pequenos. Ampliá-los com fontes de licença auditada é trabalho futuro.
- Ainda não há correção ortográfica do prefixo digitado (SymSpell/Hunspell, ADR 0008).
- Sem inferência local: só o ponto de extensão `Augmenter` e `SuggestionSource.NEURAL`.
- Aquecimento a frio de até 3,3 s com contingência estática. Dá para reduzir com um léxico pré-compilado, se o uso real mostrar necessidade.
- A fala inclui o espaço final deixado pela última sugestão (ex.: "…cabeça. "). Isso não afeta a pronúncia nos motores testados.
