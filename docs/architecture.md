# Arquitetura v0.1 — proposta de fundação
## Plataforma
Android nativo, Kotlin, Jetpack Compose, single Activity, ViewModel/StateFlow, coroutines, UDF, Room, DataStore, Gradle Kotlin DSL e version catalog. minSdk 31 (Android 12); compile/target SDK estáveis compatíveis com ferramentas e distribuição, fixar versões no bootstrap. ARM64 prioritário, verificar ABI real. Sem backend obrigatório, login ou permissão INTERNET no MVP. Identificador provisório br.com.capixalma; confirmar namespace antes de publicar.

SM-P619: edição LTE 2022, 4 GB RAM, tela 10,4" 2000x1200, USB 2.0, câmera frontal 5 MP. SoC confirmado via ADB em 2026-12-04: SM7125 (Snapdragon 720G), arm64-v8a, Android 14 (API 34), ~3,4 GiB de RAM visível ao sistema (ver docs/sprint-000.md). Não presumir aceleração neural ou câmera externa funcional.

## Módulos Gradle
:app (composition root, navegação, DI manual inicialmente)
:core:domain (Kotlin puro, entidades, contratos, casos de uso)
:core:data (Room, DataStore, repositórios, migrações)
:core:designsystem (componentes acessíveis)
:feature:communication (compositor, teclado, frases, sugestões)
:feature:settings (perfil, acessibilidade, voz)
:engine:prediction (léxico, ranking; adaptador neural futuro)
:engine:speech (Android TTS; adaptador offline alternativo)
:engine:input (toque, teclado, switch; interfaces para olhar)
:engine:vision (futuro, câmera e estimadores)
Criar apenas módulos necessários à sprint; dependências apontam para contratos do domínio, nunca entre features diretamente. App injeta implementações. Sem microserviços.

## Fluxo
InputAdapter -> InputAction -> CommunicationViewModel -> reducer/use cases -> CommunicationState -> Compose. PredictionEngine recebe snapshot do rascunho e contexto autorizado, devolve sugestões identificadas com revision; cancelar trabalho obsoleto. Speak só por ação explícita do usuário, nunca por sugestão automática. SpeechEngine retorna estado de disponibilidade, fila, início, conclusão, erro e cancelamento. Texto permanece acessível mesmo sem voz.

## Contratos (conceituais)
PredictionEngine.suggest(request): List<Suggestion> (suspend); request inclui locale, prefixo, texto, revision e limite. Suggestion inclui id, replacementRange, text, source e score. Aceitação valida revision e intervalo. SpeechEngine.speak(text, voiceConfig), stop(), availability(); eventos assíncronos com utteranceId. InputAdapter.events: Flow<InputAction>; ações semânticas Select, Insert, Delete, Navigate, Confirm, Cancel, Speak, Stop. CameraProvider.frames: Flow<Frame> com timestamp monotônico, orientação e close explícito; capacidade e erros observáveis. GazeEstimator estima posição/confiança, nunca fala diretamente. Contratos concretos devem ser testáveis com fakes.

## Persistência
Room: Phrase(id, categoryId, text, order, favorite), Category, LearnedSequence(context, next, count, lastUsed — ADR 0008, schema 2), Draft(id, text, revision), Profile(id, locale), Calibration(profileId, cameraId, orientation, parameters, version). Histórico de conversas desativado por padrão; aprendizado pessoal opt-in e apagável. DataStore para preferências não sensíveis. Banco privado, backup automático excluído para conteúdo sensível; criptografia adicional com chave Android Keystore avaliada antes de armazenar histórico/voz. Migrações testadas, sem destructive fallback. Exportação/importação explícita via SAF, formato versionado, validar tamanho/schema e oferecer backup protegido antes de incluir dados pessoais.

## Predição
Implementação atual: ADR 0008 (léxico autoral versionado + regras de concordância/regência + trigramas + aprendizado pessoal opt-in; medições em docs/predictive-communication-report.md). Fase 1: léxico pt-BR licenciado, trie/prefixo, frequência, bigramas, personalização local opcional, acentos e abreviações. Avaliar SymSpell/Hunspell e KenLM conforme licença e desempenho; não depender deles para MVP. Ranking determinístico e cancelável. Fase 2: pequeno modelo quantizado (candidatos Gemma 3 270M, Qwen 0.5–0.6B), runtime LiteRT-LM ou llama.cpp mediante prova de conceito ARM64 e auditoria de licença. Modelo opcional, desligável, sem execução concorrente pesada com visão; fallback lexical imediato. Sem treinamento no tablet; experimentos externos com dados sintéticos ou consentidos. Artefatos versionados, checksum, origem, licença e avaliação; nunca incluir dados pessoais no Git.

## Voz
Android TextToSpeech com voz pt-BR instalada que não requer rede; verificar em modo avião, apresentar diagnóstico e configuração se indisponível. Alternativa local aberta a pesquisar, incluindo licença dos pesos. Personalização de voz futura somente com consentimento explícito, processamento controlado, revogação e exclusão. Não bloquear comunicação textual.

## Visão e entradas futuras
Camera2/CameraX interna; USB UVC via adaptador auditado; IP RTSP opcional e separado. Pipeline latest-frame-only, resolução adaptativa 640x480/720p inicialmente; testar 1080p, 4K apenas se útil e viável. MediaPipe Face Landmarker/OpenCV como candidatos; landmarks não equivalem a eye tracking preciso. Calibração por usuário, posição, câmera e orientação; dwell ajustável, histerese, confiança mínima, pausa, cancelamento e confirmação; perda de rosto suspende seleção. Testar máscara ventilatória, óculos, iluminação e fadiga. Nunca armazenar frames por padrão. USB 2.0 limita largura de banda; testar MJPEG, energia e carregamento simultâneo com hub. Eye tracker dedicado opcional se RGB insuficiente. Switch HID e varredura devem continuar disponíveis.

## Recursos
Metas iniciais, não resultados: sugestão lexical p95 <=100 ms, neural opcional p95 <=2 s, ação visual p95 <=100 ms, sem ANR/OOM em sessão de 60 min. Medir PSS, temperatura, bateria, latência, taxa de erros e toques economizados no SM-P619. Meta provisória PSS <=300 MB núcleo e <=1 GB com modelo; ajustar com medições. Suspender IA/visão sob pressão de memória ou calor; preservar compositor e voz. Sem câmera/microfone em background.

## Referências
- https://developer.android.com/topic/architecture/recommendations
- https://developer.android.com/topic/architecture/data-layer/offline-first
- https://www.samsung.com/br/tablets/galaxy-tab-s/galaxy-tab-s6-lite-gray-64gb-sm-p619nzavzto/
