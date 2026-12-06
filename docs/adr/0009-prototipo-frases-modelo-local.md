# ADR 0009 — Protótipo de frases com modelo de linguagem local (experimental)
Status: proposta para revisão do mantenedor. Data: 2026-12-05. Evolui o ADR 0008 (fonte `NEURAL`) com base em `docs/llm-benchmark-report.md` (rodadas 1 a 3) e no pedido do mantenedor de testar o uso com um paciente.

## Contexto
O benchmark mostrou que um Qwen3-0.6B ajustado (LoRA), com decodificação por ramos e filtro de contrato, economiza bem mais toques que o preditor lexical no conjunto de teste: 57,5% contra 36,3%, com 12 posições.
- No SM-P619, a configuração otimizada (vocabulário pt-BR de 25.175 tokens, Q4_0, mmap sem reorganização de pesos, cache de prefixo) ocupa 32 MB de memória própria e 261 MB de páginas de arquivo descartáveis.
- O p95 fica abaixo de 1 s isolado.
- Falta saber se a experiência de uso ajuda uma pessoa real, e isso só um teste supervisionado responde.

## Decisões
1. **O protótipo é opcional e não entra no build normal.**
   - O módulo `:engine:llm` (llama.cpp, MIT, via NDK) só existe com `-Pcapixalma.llm=true` e o código em `ml/vendor/llama.cpp`.
   - Ele só entra nos tipos de build `debug` e `profile`.
   - O CI, o `release` e os builds sem a flag não mudam.
2. **O modelo nunca vai no APK.**
   - Ele é copiado via adb para a pasta externa do app (`ml/device/install_llm_model.sh`) e movido para o armazenamento interno no primeiro uso.
   - Sem o arquivo, ou com o interruptor `desligado`, o app se comporta exatamente como antes.
   - O app carrega o motor por reflexão; o código principal não depende do módulo.
3. **Duas fases na tela, com o lexical sempre primeiro.**
   - As sugestões do motor principal aparecem imediatamente, como antes.
   - As frases do modelo chegam depois e ocupam no máximo metade das posições, sem deslocar o que já está na tela (`SuggestionSlots`).
   - Uma nova edição cancela o cálculo nativo.
   - O modelo não roda enquanto o app fala.
   - Uma palavra isolada que repete uma sugestão lexical é descartada.
4. **Contrato fora do modelo** (`NeuralContract`, porte das regras do benchmark, com testes no CI). Toda continuação que inventa alarme ou socorro, nome, número, contato ou lacuna, que repete em laço, ecoa o prompt ou foge do português é descartada antes de ser exibida.
5. **Sem fala automática e sem registro de texto.**
   - Escolher uma frase só a insere no rascunho; falar continua exigindo "Falar".
   - Os logs contêm só durações e contagens de tokens.
6. **Recursos:**
   - a thread nativa roda com prioridade um pouco abaixo da normal;
   - o modelo é liberado sob pressão de memória em segundo plano e recarregado sob demanda;
   - exige arm64 com dotprod, e sem isso o app segue só com o lexical.

## Consequências
- O teste de uso é possível sem mudar o produto distribuído.
- O módulo nativo traz cerca de 6,8 MB ao APK de teste.
- **O vocabulário reduzido e o ajuste vêm de dados sintéticos.** Em uso real, frases fora do domínio podem ser piores, e o teste com paciente serve justamente para isso.
- Antes de qualquer distribuição, são necessários:
  - um ADR de distribuição: download explícito do modelo, licenças Apache-2.0 do Qwen3 e MIT do llama.cpp com avisos, exclusão;
  - a vendorização fixada do llama.cpp, com SBOM;
  - um build com verificação de dependências;
  - uma avaliação com mais pessoas.

## Alternativas descartadas
- **Integrar o modelo no APK:** contraria a preparação aprovada (sem pesos no app) e aumenta o APK em cerca de 270 MB.
- **LiteRT-LM:** o suporte ao Qwen3 não foi verificado.
- **Processo separado via adb:** não serve para um teste de uso real.
