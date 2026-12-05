# ADR 0006 — Comunicação essencial (Sprint 001)
Status: proposta para revisão do mantenedor. Data: 2026-12-04.

## Contexto
A Sprint 001 entrega compositor, teclado pt-BR, frases, voz offline, persistência e chamada de atenção (docs/sprint-001-plan.md). Este ADR registra as decisões de estrutura e a evolução dos contratos do ADR 0003. É compatível com o ADR 0004 (hardware sob demanda): entradas futuras chegam como `InputAdapter`/`InputAction` e nenhuma fonte de entrada consegue produzir `ConfirmedUtterance` sozinha.

## Decisões
### Módulos
Só foram criados os módulos que têm implementação nesta sprint:
- `:core:domain` (Kotlin puro): editor, regras de fala, modelos e interfaces de repositório.
- `:core:data` (Room + DataStore).
- `:engine:speech` (Android TTS).
- `:app` (UI Compose, ViewModel, DI manual, chamada de atenção).

A UI fica em `:app` até existir uma segunda feature que justifique `:feature:*`. `:core:designsystem` ainda não existe; os componentes acessíveis estão em `app/ui/components`.

### Editor controlado pelo domínio
`EditorState` (imutável) mantém texto, seleção (âncora/foco) e desfazer/refazer:
- Cursor e apagar respeitam grafemas (`BreakIterator`): emoji composto e acento combinante nunca são partidos.
- Toda alteração de texto passa por `Draft.replace`, então a revisão só cresce, inclusive ao desfazer.
- A digitação contínua é agrupada por palavra no desfazer, para poupar toques.
- O histórico de desfazer fica só em memória: não há histórico de conversas.
- Limite de 2.000 caracteres.

A UI não usa o teclado do sistema na tela principal. O teclado próprio e o teclado físico enviam ações ao ViewModel; tocar no texto posiciona o cursor. Seleção por arrasto não existe: há botões de selecionar palavra e selecionar tudo (sem gestos complexos).

### Apagar tudo sem confirmação (decisão do mantenedor, 2026-12-04)
"Apagar tudo" apaga o texto direto, sem diálogo de confirmação. Essa é uma exceção consciente à regra "nenhuma ação destrutiva sem confirmação" (requirements.md): a ação é reversível com Desfazer na mesma sessão, e o diálogo custava um toque a mais em uma ação frequente. O histórico de desfazer fica só em memória, então, se o processo for encerrado logo depois de apagar, o texto apagado não volta.

### Teclado
- Layout fixo QWERTY com `ç`, mais as camadas de acentos e de números/pontuação.
- Shift em três estados: desligado, uma letra, travado.
- A maiúscula automática no início de frase é configurável. Com ela ligada, a primeira letra da frase sai sempre maiúscula; para escrever em minúscula, o usuário desliga a opção.
- Teclado físico: caracteres, Backspace/Delete, setas (com Shift para estender e Ctrl para pular palavra), Home/End, Ctrl+A, Ctrl+Z, Ctrl+Y/Ctrl+Shift+Z, **Enter = Falar**, **Esc = Parar**. Enter é uma tecla de ação intencional. As teclas mortas de acento (ABNT2) ainda não são tratadas (pendência).

### Fala
- `SpeechRequestIssuer` substitui `Draft.confirmForSpeech` (ADR 0003): ID `sessão-contador` único por pedido, inclusive ao repetir o mesmo texto. O construtor de `ConfirmedUtterance` continua `internal`.
- `TtsSpeechEngine` usa **somente vozes pt-BR que não requerem rede**. Vozes de rede enviariam o texto para servidores e falhariam offline, por isso nunca são escolhidas, mesmo que sejam as únicas.
- Ordem de tentativa: o motor padrão primeiro e depois os demais instalados (`<queries>` com `TTS_SERVICE`). Motores que não listam vozes são aceitos se declararem síntese embarcada para pt-BR.
- `QUEUE_FLUSH`: uma nova fala interrompe a anterior, que é encerrada como `Cancelled`.
- Callbacks de pedidos encerrados ou de instâncias anteriores do motor (geração) são descartados.
- Quando o sistema recusa um `speak` (serviço desconectado), o pedido falha com o texto preservado e o motor se reconecta sozinho. Isso foi observado no SM-P619 ao encerrar o serviço da Samsung.
- Áudio em `USAGE_MEDIA`/`CONTENT_TYPE_SPEECH`.
- O texto nunca entra em logs. As métricas registram só nomes e milissegundos.
- `SpeechAvailability.InitializationFailed` foi adicionado.

### Ações explícitas de fala
Só falam: Falar, Enter, Sim, Não, Testar voz e, **se o usuário ativar**, o toque em frase (desligado por padrão). Por padrão, o toque em frase insere o texto no cursor, com espaço, sem sobrescrever o rascunho.

### Persistência
- Room 2.8.5, banco versão 1, com schema exportado (`core/data/schemas`) e validado em teste instrumentado. Sem `fallbackToDestructiveMigration`.
- Tabelas: `category`, `phrase` (FK com CASCADE) e `draft` (linha única).
- O rascunho é gravado com upsert condicional `WHERE excluded.revision > draft.revision`, e as gravações do processo são serializadas por `Mutex`. Uma revisão antiga nunca sobrescreve uma nova.
- Gravação com debounce de 300 ms e flush imediato em `onStop`. **Janela de perda**: até 300 ms de digitação, se o processo morrer em primeiro plano antes do debounce (crash). A morte em segundo plano ocorre depois do `onStop`, quando já houve flush.
- Seeds genéricos inseridos em `onCreate` do banco, sem dados pessoais e com formas neutras de gênero quando possível.
- DataStore guarda só preferências não sensíveis. O backup continua desabilitado (Sprint 000).
- Room 3 (`androidx.room3`) não foi adotado: é um major novo, com pacote diferente. A migração será avaliada em ADR próprio.

### Chamada de atenção
- Tom de dois níveis sintetizado em memória (`AudioTrack`, sem arquivo e sem licença de terceiros), em loop, no canal de **alarme**, para soar mesmo no modo silencioso.
- Feedback visual em tela cheia e botão Parar grande. Para sozinha após 120 s.
- Avisa quando o volume de alarme está zerado. O texto deixa claro que não é serviço de emergência.

### Navegação e preferências
- Navegação por estado no ViewModel, sem biblioteca de navegação.
- Ajustes usam botões de passo (sem sliders, que exigem arrastar).
- Escala de texto própria somada à do sistema. Alvos de 64, 80 ou 96 dp, nunca abaixo de 48 dp. As teclas encolhem até 48 dp quando o alvo preferido não cabe, para não cortar.
- A gestão de frases (cuidador) usa o teclado do sistema em diálogos. A comunicação não é bloqueada.

### Build `profile`
Igual ao release (R8, sem depuração), assinado com a chave de debug local, só para medir desempenho no aparelho. Nunca deve ser distribuído.

## Consequências
- Novas dependências: Room 2.8.5 + plugin, KSP 2.3.14 (só build), DataStore 1.3.0 e lifecycle-viewmodel-compose 2.11.0. Só em testes: ui-test-junit4-accessibility (ATF) e kotlinx-coroutines-test.
- Auditoria de `releaseRuntimeClasspath` (o que entra no APK): AndroidX, Kotlin/kotlinx, okio, guava listenablefuture, jspecify e jetbrains annotations, **todos Apache-2.0**, compatíveis com GPL v3.
- Dependências só de teste (não distribuídas): ATF, guava, jsr305 e j2objc (Apache-2.0); protobuf-javalite e hamcrest (BSD-3); jsoup e checker-qual (MIT); JUnit 4 (EPL-1.0).
- O inventário SPDX/SBOM formal continua pendente antes de distribuir.
- O APK de release passou de ~1,2 MB para ~2,6 MB (Room/SQLite, DataStore).
- Os contratos de predição e entrada (ADR 0003) seguem sem implementação.
