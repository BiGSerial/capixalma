# Sprint 001 — Comunicação essencial
Status: autorizada para implementação; merge e publicação dependem de revisão.
Base: developed, Sprint 000. Este plano substitui apenas a limitação de escopo Sprint 000 em AGENTS.md e CLAUDE.md; demais regras continuam.

## Entregas
- COM-001: compositor livre, cursor, seleção, inserção, apagar, desfazer e revisão monotônica. Preservar texto ao falar, parar ou falhar.
- COM-002: teclado próprio pt-BR com letras, acentos, números, pontuação, espaço e edição; suporte a teclado físico e TalkBack. Layout estável, paisagem prioritária, retrato funcional; alvos mínimos 48dp, principais configuráveis 64–96dp quando couberem, sem clipping. Não depender de gestos complexos.
- COM-003: implementar SpeechEngine com Android TTS, descoberta de motores (queries TTS_SERVICE quando necessário), inicialização assíncrona, voz pt-BR que não requer rede, diagnóstico de indisponibilidade, orientação de instalação pelo sistema, falar/parar e descarte de callbacks obsoletos. Identificador único por solicitação, inclusive repetição do mesmo rascunho. ConfirmedUtterance somente por ação explícita; nunca pronunciar sugestões automaticamente. Testar em modo avião; não adicionar INTERNET.
- COM-004/005/011: frases rápidas editáveis, categorias, favoritos, sim/não; seleção preenche compositor ou oferece ação explícita de falar; não sobrescrever rascunho silenciosamente. Seeds genéricos, incluindo conversa espontânea, humor, necessidades, conforto e família; sem dados pessoais.
- COM-006/007: Room, repositórios, migrações não destrutivas, persistência de rascunho e recuperação após morte do processo. Serializar gravações para impedir revisão antiga de sobrescrever nova. Documentar janela de perda caso haja debounce. DataStore para preferências. Sem histórico de conversas por padrão; backup sensível desabilitado.
- COM-008: mensagem ampliada, acessível, retornar sem perder texto.
- COM-009: chamada sonora local explícita, botão parar, feedback visual e teste de volume; não prometer alcance nem tratar como emergência. Meio independente de chamada continua necessário.
- COM-010: tamanho de fonte e alvos, contraste, tema e configuração de voz; cuidador pode configurar sem bloquear comunicação. Evitar alterações acidentais.
- COM-012: homologação no SM-P619 Android 14, Snapdragon 720G, ~3,4 GiB utilizáveis. Testar modo avião, retrato/paisagem, fonte ampliada, TalkBack, teclado físico quando disponível, falha TTS, repetição e cancelamento, recuperação de processo, sessão prolongada. Registrar PSS, latência e estabilidade; não inventar medições.

## Arquitetura e limites
Reutilizar Draft, InputAction, PredictionEngine e SpeechEngine; evoluir contratos mediante ADR. UDF/StateFlow, coroutines, DI manual, módulos mínimos conforme necessidade. PredictionEngine pode ficar sem implementação; não iniciar corpus, n-gramas, LLM, câmera, olhar, voz clonada ou backend. Sugestões de frases locais são permitidas, sem fingir predição lexical. Não adicionar permissões desnecessárias. Não armazenar texto em logs. Auditar novas dependências e atualizar checksums; inventário SPDX/SBOM antes de distribuição. Corrigir referências documentais quebradas e verificar CI remoto do baseline.

## Aceite
Build limpo, testes unitários de reducer, edição Unicode, revisão, confirmação e identificadores de fala; testes Room de persistência/migração, fakes TTS para estados e callbacks, testes Compose dos fluxos principais e acessibilidade. Executar assembleDebug test lint assembleDebugAndroidTest assembleRelease e auditoria de manifesto. Teste físico em modo avião com voz local instalada, se disponível; se não, registrar bloqueio e não declarar TTS homologado. Medir latência e memória comparando com Sprint 000; metas iniciais não são resultados. Relatório docs/sprint-001.md com comandos, resultados, limitações, riscos e evidências sem dados pessoais. Não avançar Sprint 002, não fazer push/merge/release sem autorização, não inserir coautoria IA.
