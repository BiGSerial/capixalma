# 1. Visão geral

[Índice](README.md) · [2. Usando o aplicativo →](02-uso-do-app.md)

## O que é

O Capixalma é um aplicativo Android livre (GPL-3.0) e gratuito de **comunicação aumentativa e alternativa (CAA)**. É feito para pessoas que perderam ou estão perdendo a fala por condições neurodegenerativas. A pessoa escreve tocando em sugestões ou no teclado, e o tablet fala por ela.

Ele nasceu para um caso real: o pai do mantenedor, que usa o app num tablet Samsung Galaxy Tab S6 Lite (SM-P619).

## Princípios que não mudam

- **Funciona sem internet.** O app não tem permissão de internet; ela é removida explicitamente do manifesto.
- **Sem conta, anúncios, assinatura, telemetria ou API paga.**
- **A pessoa decide o que é dito.** Nada é falado sem um toque em "Falar". Sugestões, inclusive as da IA, só acrescentam texto.
- **Os dados ficam no aparelho.** O aprendizado é opcional e pode ser apagado. O backup automático em nuvem fica desligado.
- **Acessibilidade em primeiro lugar.**
  - Alvos de toque grandes (64–96 dp) e alto contraste.
  - As posições das sugestões não mudam enquanto continuam válidas.
  - Suporte a leitor de tela e teclado físico.
  - Toda ação destrutiva pede confirmação.
- **Hardware acessível.** A referência é um tablet de entrada: Snapdragon 720G, 4 GB de RAM, Android 14.

O texto completo está no [MANIFESTO](../../MANIFESTO.md) e em [PRIVACY.md](../../PRIVACY.md).

## Em que fase estamos

| Etapa | Situação |
|---|---|
| Sprint 000: fundação | Concluída: projeto, CI, lint, testes, toolchain ([relatório](../sprint-000.md)). |
| Sprint 001: comunicação essencial | Concluída: compositor, teclado, frases e favoritos, rascunho salvo, Sim/Não, Ampliar, chamada de atenção, voz offline com Android TTS e Piper ([relatório](../sprint-001.md)). |
| Comunicação preditiva lexical | Implementada: gramática, vocabulário pt-BR, correção de grafia, aprendizado opcional ([relatório](../predictive-communication-report.md)). |
| IA embarcada (frases por modelo local) | **Protótipo experimental**, fora dos builds de distribuição. Em teste supervisionado com o primeiro usuário ([piloto](../llm-patient-pilot.md)). |
| Varredura com acionador (switch), visão e olhar, voz personalizada | Planejados ([roadmap](../roadmap.md)). |

Ainda **não há versão publicada** (0.0.1). O app não é dispositivo médico nem serviço de emergência.

## Arquitetura em uma página

```
            ┌──────────────── app (Compose, ViewModel, DI manual) ────────────────┐
toque  ──►  │ MainScreen ─► CommunicationViewModel ─► estado da tela (StateFlow)   │
            │                 │          │              │                         │
            └─────────────────┼──────────┼──────────────┼─────────────────────────┘
                              ▼          ▼              ▼
                 engine/prediction   engine/speech   core/data
                 (sugestões, grafia, (Android TTS)   (Room: frases, rascunho,
                  aprendizado)       engine/piper     aprendizado; DataStore:
                              │      (voz neural      ajustes)
                              ▼       offline)
                 engine/llm (opcional, só no protótipo:
                 modelo local via llama.cpp)
```

| Módulo | Papel |
|---|---|
| `core/domain` | Kotlin puro: contratos (`PredictionEngine`, `SpeechEngine`), editor de texto, ajustes. |
| `core/data` | Banco Room `capixalma.db`, ajustes em DataStore, repositórios. |
| `engine/prediction` | Motor lexical, vocabulário, correção, aprendizado pessoal, filtros da IA. |
| `engine/speech` | Voz do sistema (Android TTS), só vozes pt-BR que funcionam sem rede. |
| `engine/piper` | Voz neural offline (Piper via sherpa-onnx), instalada por pacote verificado. |
| `engine/llm` | Protótipo: modelo de linguagem local (llama.cpp). Só existe com `-Pcapixalma.llm=true`. |
| `app` | Telas, ViewModel, roteamento de voz, chamada de atenção, registro de toques do protótipo. |

Os detalhes estão em [architecture.md](../architecture.md) e nos [ADRs](../adr/).

---

[Índice](README.md) · [2. Usando o aplicativo →](02-uso-do-app.md)
