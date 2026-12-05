# ADR 0003 — Contratos de domínio para predição, voz e entrada
Status: proposta para revisão do mantenedor. Data: 2026-12-04. Parcialmente evoluído pelo ADR 0006 (`SpeechRequestIssuer` substitui `Draft.confirmForSpeech`; `SpeechAvailability.InitializationFailed`) e pelo ADR 0008 (`PredictionContext`, `SuggestionKind`, `EditorState.applySuggestion`, `SuggestionSlots`, `ActivationGuard`, `LanguageLearner`/`LearningRepository`).

## Contexto
A fundação precisa preparar predição lexical, IA local, síntese de voz, rastreamento ocular e entradas alternativas, sem implementar funcionalidades de sprints futuras nem criar módulos vazios.

## Decisão
Os contratos conceituais de docs/architecture.md ficam em `:core:domain` (Kotlin puro) como **interfaces e tipos, sem implementação**:
- `PredictionEngine.suggest(PredictionRequest): List<Suggestion>` (suspend). `Suggestion` carrega a `revision` para a qual foi calculada; `Draft.accept` rejeita sugestões obsoletas ou fora do intervalo.
- `InputAdapter.events: Flow<InputAction>` com as ações semânticas Select, Insert, Delete, Navigate, Confirm, Cancel, Speak e Stop.
- `SpeechEngine`: `speak`, `stop`, `availability` e `events` (Queued, Started, Completed, Cancelled, Failed, cada um com `utteranceId`).
- `ConfirmedUtterance` tem construtor `internal`. Só `Draft.confirmForSpeech(InputAction.Speak, …)` o produz, o que torna explícita no código a regra "nunca falar texto gerado sem confirmação". Isso é uma salvaguarda de projeto, visível em revisão de código, e não uma barreira de segurança: qualquer código do app pode passar `InputAction.Speak`. As revisões devem conferir que só a UI emite essa ação a partir de um gesto do usuário.
- `ConfirmedUtterance.toString()` não inclui o texto, para que o conteúdo falado não vaze em logs.

## Fora desta decisão
- Visão (`CameraProvider`, `GazeEstimator`) não ganha tipos agora. O olhar entrará como um `InputAdapter` (estimador → dwell → `Select`), então o contrato de entrada já o acomoda. Tipos de frame e calibração dependem da PoC da Sprint 004.
- Módulos `:engine:*`, `:core:data` e `:core:designsystem` serão criados quando houver implementação (Sprints 001–005).

## Consequências
- `:core:domain` passa a expor `kotlinx-coroutines-core` 1.11.0 (Apache-2.0), que o app já usava de forma transitiva (1.9.0, agora alinhado em 1.11.0 pelo BOM).
- Os contratos podem mudar nas sprints que os implementam. Mudanças devem atualizar esta ADR.
