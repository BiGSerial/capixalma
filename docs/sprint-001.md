# Sprint 001 — Comunicação essencial: relatório
Data: 2026-12-04. Branch: `feature/sprint-001-communication` (base `developed`). Plano: [sprint-001-plan.md](sprint-001-plan.md). Decisões: [ADR 0006](adr/0006-comunicacao-essencial.md).

## Entregas
| Item | Situação |
|---|---|
| COM-001 Compositor | Feito. Cursor, seleção, inserção, apagar (para trás e para frente), desfazer/refazer agrupado por palavra, revisão monotônica e edição por grafema Unicode. Tocar no texto posiciona o cursor. |
| COM-002 Teclado pt-BR | Feito. QWERTY com ç, camada de acentos, camada de números/pontuação e Shift de 3 estados. Maiúscula automática configurável. Teclado físico com atalhos. Alvos de 48–96 dp sem corte. |
| COM-003 Voz | Feito. Android TTS só com voz pt-BR **offline**, descoberta de motores, diagnóstico, orientação de instalação pelo sistema, falar/parar, ID único por pedido, descarte de callbacks obsoletos e reconexão automática. |
| COM-004/005/011 Frases, Sim/Não | Feito. 5 categorias genéricas com 30 frases. Favoritas. Edição, criação e exclusão (com confirmação). Tocar insere no cursor; falar ao tocar é opcional e vem desligado. "Salvar texto atual como frase". Sim/Não falam sem mexer no rascunho. |
| COM-006/007 Persistência | Feito. Room v1 (schema exportado e testado), upsert condicional por revisão, `Mutex`, debounce de 300 ms + flush em `onStop`, DataStore para preferências. Sem histórico de conversas. |
| COM-008 Mensagem ampliada | Feito. Maior fonte que cabe, botão "Virar" (180°) e retorno sem perda. |
| COM-009 Chamada de atenção | Feito. Tom sintetizado no canal de alarme, sobreposição visual com Parar grande, parada automática em 120 s, aviso de volume zerado e "Testar som". |
| COM-010 Ajustes | Feito. Tema, tamanho do texto, tamanho dos botões, maiúscula automática, falar ao tocar, velocidade/tom da voz, diagnóstico e testes. |
| COM-012 Homologação | Feita no SM-P619, com pendências listadas abaixo. |

### Correções herdadas da Sprint 000
- **ID único de fala:** `SpeechRequestIssuer` gera `sessão-contador`; o mesmo texto falado duas vezes recebe IDs distintos (teste unitário).
- **CI remoto do baseline:** verde em `developed` (run 47456631539). Esta branch ainda não rodou CI porque não houve push.
- **Referências documentais:**
  - `libs.versions.toml` apontava para `docs/toolchain.md`, que não existe; corrigido para `docs/adr/0002-toolchain.md`.
  - `CLAUDE.md` e `AGENTS.md` listavam só o ADR 0001 e diziam "somente Sprint 000". Agora apontam para todos os ADRs e para o plano da sprint autorizada. Nenhuma outra regra foi alterada.
  - O número do ADR desta sprint passou de 0004 para 0006, porque o mantenedor publicou os ADRs 0004 e 0005 durante a sprint.
- **Diagnóstico do TTS:** `tts_default_synth = null` só indica que o padrão nunca foi alterado. O aparelho tem os motores Samsung (`com.samsung.SMT`, com pacote `lang_pt_br` instalado) e Google. O app escolheu **Samsung, voz `pt-BR-SMTf00`, offline**.
- **Texto preservado com voz indisponível:** coberto por testes unitários e verificado no aparelho (ver Falha de TTS).

## Comandos executados
```bash
./gradlew clean
./gradlew --dependency-verification=strict assembleDebug test lint assembleDebugAndroidTest \
  :core:data:assembleDebugAndroidTest assembleRelease assembleProfile    # BUILD SUCCESSFUL
scripts/check-manifest-permissions.sh                                     # Permissões OK
GRADLE_USER_HOME=$(mktemp -d) ./gradlew --write-verification-metadata sha256 ...  # cache vazio
adb.exe shell am instrument -w -r br.com.capixalma.core.data.test/androidx.test.runner.AndroidJUnitRunner
adb.exe shell am instrument -w -r br.com.capixalma.debug.test/androidx.test.runner.AndroidJUnitRunner
```

## Resultados automatizados
| Conjunto | Resultado |
|---|---|
| Unitários `:core:domain` | 33/33 (editor 18, IDs de fala 5, Draft 5, sugestões 3, preferências 2) |
| Unitários `:engine:speech` | 13/13 (escolha de voz, fallback de motor, ciclo de fala, cancelamento, callbacks obsoletos, reconexão) |
| Unitários `:core:data` | 2/2 (DataStore) |
| Unitários `:app` (ViewModel) | 15/15 |
| Instrumentados `:core:data` no SM-P619 | 6/6 (upsert por revisão, seleção, seeds, CRUD, cascade, schema v1) |
| Instrumentados `:app` no SM-P619 | 6/6 (abertura real, digitar e falar, Sim, frase, apagar e desfazer, acentos/números), **com checagens ATF** |
| Lint (`warningsAsErrors`) | 0 problemas em `app`, `core/data` e `engine/speech` |
| Manifesto de release | sem `android.permission.*`, sem INTERNET, câmera ou microfone; `<queries>` só para `TTS_SERVICE` |
| Verificação de dependências | regenerada com cache vazio; os 16 binários novos do APK conferidos por SHA-256 contra Google Maven/Maven Central |

## Homologação física — SM-P619 (Android 14, Snapdragon 720G)
Build `profile` = release com R8, assinado com a chave debug local, só para medição. Os números são medições reais, não metas.

| Medição | Resultado | Referência |
|---|---|---|
| Abertura a frio (`am start -W -S`), modo avião, 10 amostras | 507–568 ms (mediana ~539 ms); 1 outlier de 931 ms | Sprint 000: 1.049–1.139 ms, mas em build **debug** e só o shell: não comparável |
| Abertura a frio, build debug (3 amostras) | 1.945–2.312 ms | Debug com StrictMode e sem R8 |
| Voz pronta após abrir (`tts_init_ready`), modo avião | 357–795 ms (mediana ~383 ms) | — |
| Rascunho restaurado (`draft_restore`) | 268–640 ms (mediana ~293 ms) | — |
| Do pedido ao início da fala (`tts_start_latency`), modo avião, 10 pedidos | 4–44 ms (mediana ~12 ms) | — |
| Reconexão após o motor cair | 277 ms | — |
| PSS em repouso após abrir (3 amostras) | 58,0–58,8 MB | Meta provisória ≤ 300 MB; Sprint 000 (debug, shell): ~92 MB |
| APK release | 2,63 MB | Sprint 000: 1,23 MB |

### Funcionamento offline
O modo avião foi ativado (`airplane_mode_on=1`, sem rede padrão, `ping` com "Network is unreachable"). Em seguida:
- abertura a frio e voz prontas;
- 10 de 10 pedidos de fala iniciaram (5 do rascunho e 5 do Sim);
- diagnóstico: "Voz pronta, sem internet: Mecanismo texto-para-fala Samsung (pt-BR-SMTf00)".

### Estabilidade
- Monkey 1: 3.500 eventos em 127 s. 0 crash e 0 ANR. PSS de 59 a 74 MB.
- Monkey 2 (sessão prolongada): **994 s** (~16,5 min), interrompido pelo limite de tempo. O PID foi o mesmo do início ao fim, sem reinício. 0 crash e 0 ANR. PSS entre 72,5 e 86,1 MB, sem tendência de crescimento. 37 falas disparadas.
- Os dois rodaram em modo avião, com volumes reduzidos, que foram restaurados depois.

### Recuperação após morte do processo
- App em segundo plano encerrado por `am kill`: o texto "Oi" foi recuperado.
- `force-stop` em primeiro plano 1 s depois de digitar: "Oi ok" foi recuperado.

### Falha de TTS
Encerrei à força o serviço Samsung TTS (`am force-stop com.samsung.SMT`) com o app aberto:
- 1º pedido: falhou com "Não foi possível falar. O texto continua na tela." e o texto foi preservado.
- O motor se reconectou sozinho em 277 ms, e o 2º pedido falou.
- Antes dessa correção, encontrada neste teste, todas as falas falhavam até o usuário ir aos Ajustes.

### Layout e acessibilidade
- Paisagem e retrato com fonte do sistema 1,3 e botões "Muito grande": nada essencial cortado; a grade de frases rola.
- Após esse teste, a linha de edição ganhou altura uniforme.
- Auditoria por `uiautomator` na tela principal: 56 controles tocáveis, todos com rótulo e nenhum abaixo de 48 dp.
- ATF (Accessibility Test Framework) ativo em todos os testes de UI: nenhuma violação.

### Teclado físico
Simulado por eventos de tecla injetados (`input text`, `input keyevent`, `input keycombination`), que seguem o mesmo caminho de um teclado USB/Bluetooth. Funcionaram:
- digitação;
- Ctrl+A e Backspace;
- Ctrl+← (pula palavra) e Delete;
- Ctrl+Z;
- End;
- Enter fala (16 ms até o início).

### Estado do aparelho após os testes
Restaurados: modo avião (já estava ligado na rodada do Piper e assim ficou), "permanecer ativo" (estava desligado), escala de fonte 1,1, rotação automática, TalkBack desligado e volumes de mídia/alarme (7 e 11). Os pacotes de teste foram removidos. Continuam instalados `br.com.capixalma.debug` e `br.com.capixalma.profile`, com dados de teste apenas, gerados pelo monkey e pelos testes.

## Piper TTS offline (ADR 0005 → [ADR 0007](adr/0007-piper-tts.md))
- Módulo `:engine:piper`, com sherpa-onnx 1.13.8 apenas para arm64-v8a.
  - O SHA-256 do AAR confere com o digest do release no GitHub.
  - `SpeechRouter` usa o Android TTS como contingência explícita, e o refaz antes do primeiro áudio quando o Piper falha.
- Seis vozes elegíveis (Cadu, Jeff e Faber, cada uma em INT8 e FP32), instaladas pelo SAF a partir de ZIPs autenticados pelo catálogo compilado no app.
  - Os modelos não estão no APK, e o app não tem INTERNET.
  - Edresson foi excluída por ter licença NC-SA.
- `VoiceBenchmarkTest` no SM-P619, em modo avião e build debug:
  - 6/6 pacotes instalados e o adulterado rejeitado;
  - 1º áudio com mediana de 215–348 ms (FP32) e 532–867 ms (INT8);
  - PSS carregado de ~170 MB (FP32) e ~126 MB (INT8).
  - Tabela completa no ADR 0007.
- `assembleDebug test lint`: verde, 88 testes unitários.
- **Pendente:** avaliação auditiva humana dos WAVs gerados, medição em `profile`, instalação pelo SAF na interface, sessão prolongada com o Piper e SBOM (versão do ONNX Runtime).

## Limitações e pendências
1. **TalkBack não validado manualmente.** Ao ser ativado via ADB, abriu o tutorial do sistema; conduzi-lo por gestos simulados não daria evidência confiável. A cobertura é só automática: ATF e rótulos. Precisa de teste manual.
2. **Áudio não avaliado por ouvido humano.** A fala foi confirmada pelos callbacks do motor (início e conclusão), e a chamada de atenção, pelo código e pelo monkey. Volume, inteligibilidade e alcance precisam de validação com o usuário e o cuidador.
3. **Teclado físico real não testado**: só eventos injetados. **Teclas mortas de acento (ABNT2) não são tratadas**: no teclado físico, acentos dependem de teclado com caracteres diretos.
4. **Sessão de 60 min** (meta do architecture.md) não foi cumprida: foram ~16,5 min. Temperatura e bateria não foram medidas.
5. **Teste de modo avião com voz ausente** não foi feito: não desinstalei vozes do aparelho do mantenedor. O caso é coberto por testes unitários (`NoOfflineVoiceForLanguage`).
6. A maiúscula automática força maiúscula no início de frase. Para minúscula, é preciso desligar a opção.
7. Desfazer só em memória: perde-se ao encerrar o processo; o rascunho, não.
8. Limite de 2.000 caracteres no compositor.
9. Inventário SPDX/SBOM formal pendente antes de distribuir. A auditoria manual de licenças está no ADR 0006.
10. O CI desta branch não rodou (sem push). Local: verde.
11. Room 3 não foi adotado. Avaliar em ADR próprio.
12. A abertura a frio teve 1 outlier (931 ms) em 10 amostras. A causa não foi investigada.
13. O build `profile` usa a chave debug local: não deve ser distribuído.

## Riscos
- **Voz:** depende do motor do fabricante. Em aparelhos sem voz pt-BR offline, o app fica em modo texto, com diagnóstico e orientação de instalação.
- **Chamada de atenção:** usa o canal de alarme, que pode soar alto. Ela não substitui um meio independente de chamar o cuidador, como diz o texto exibido.
- **Contratos:** os de predição e entrada (ADR 0003) seguem sem implementação. Mudanças futuras exigem ADR.
