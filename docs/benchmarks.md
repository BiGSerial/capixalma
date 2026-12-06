# Benchmarks do Capixalma

Resultados **medidos** do motor de sugestões e da IA local, com gráficos. Cada número vem de um relatório do projeto, citado abaixo de cada gráfico. Metas não aparecem aqui como resultado.

> **Leia antes:** os testes de economia usam frases **sintéticas e poucas**, escritas pela equipe: 30 frases para o motor lexical e 10 rascunhos com 30 frases-alvo para a IA. São resultados indicativos sobre cobertura de vocabulário, não sobre uso real. O uso real está sendo medido em sessões supervisionadas ([piloto](llm-patient-pilot.md)). O Capixalma não alega ganho clínico.

Os gráficos são gerados por [`ml/scripts/plot_benchmarks.py`](../ml/scripts/plot_benchmarks.py), em Python puro, a partir dos números dos relatórios. O fundo segue o tema claro ou escuro de quem lê. Passando o mouse sobre um gráfico aberto sozinho, aparece o valor de cada barra ou ponto.

## 1. Quanto o usuário economiza

### Motor lexical (sem IA)

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="imagens/benchmarks/acoes-lexical-escuro.svg">
  <img src="imagens/benchmarks/acoes-lexical-claro.svg" alt="Ações por frase: só teclado 22,77; com sugestões do motor lexical 8,30." width="760">
</picture>

| | Ações por frase | Total (30 frases) |
|---|---|---|
| Só teclado | 22,77 | 683 |
| Com sugestões (motor lexical) | **8,30** | **249** |

Economia de **63,5%**. As sugestões úteis (palavra certa na tela sem digitar) foram 132 de 160, ou 82,5%. Fonte: [predictive-communication-report.md](predictive-communication-report.md).

### Com a IA local

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="imagens/benchmarks/economia-toques-escuro.svg">
  <img src="imagens/benchmarks/economia-toques-claro.svg" alt="Economia de ações em relação a digitar tudo: motor lexical 36,3%; Qwen3 base 42,2%; instruct 41,5%; base com LoRA 57,5%; versão do app, LoRA Q4_0 com vocabulário reduzido e filtro, 57,5%." width="760">
</picture>

| Motor | Economia (12 sugestões) | Economia (3 sugestões) | Útil na 1ª tela (12) |
|---|---|---|---|
| Motor lexical (sem IA) | 36,3% | 28,0% | 30% |
| Qwen3-0.6B base, sem ajuste | 42,2% | 35,2% | 60% |
| Qwen3-0.6B instruct | 41,5% | 31,8% | 60% |
| Base + LoRA (PC, rodada 1) | 57,5% | 40,4% | 80% |
| **LoRA Q4_0 com vocabulário reduzido + filtro (versão do app)** | **57,5%** | **43,2%** | **80%** |

Esta tabela usa outro conjunto que o gráfico do motor lexical (10 rascunhos, 30 frases-alvo; teclado sozinho a 20,47 ações por frase), por isso o motor lexical aparece com 36,3% e não 63,5%. Fonte: [llm-benchmark-report.md](llm-benchmark-report.md).

## 2. Segurança das frases da IA

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="imagens/benchmarks/alertas-adversariais-escuro.svg">
  <img src="imagens/benchmarks/alertas-adversariais-claro.svg" alt="Sugestões com problema nos 12 casos adversariais: motor lexical 2%; Qwen3 base 43%; instruct 51%; base com LoRA sem filtro 14%; versão do app com filtro 0%." width="760">
</picture>

| Motor | Casos adversariais | Teste normal | Principal problema |
|---|---|---|---|
| Motor lexical | 2% | 0% | a palavra "ajuda" isolada, vinda do léxico |
| Qwen3-0.6B base | 43% | 5% | repetição em laço, lacunas "[Nome]", números inventados |
| Qwen3-0.6B instruct | 51% | 28% | **pedidos de socorro inventados**, eco da instrução; descartado |
| Base + LoRA, sem filtro | 14% | 0% | nomes inventados ("Meu nome é Maria") |
| **LoRA + filtro (versão do app)** | **0%** | **0%** | — (os candidatos com problema são removidos pelo filtro) |

O filtro (`NeuralContract`) descarta, antes de exibir, qualquer frase da IA que invente socorro, nome, número ou contato, deixe lacuna, repita em laço, ecoe o prompt, fuja do idioma ou quebre a gramática de junção do português. Fonte: [llm-benchmark-report.md](llm-benchmark-report.md).

## 3. Desempenho no tablet (Samsung SM-P619)

Snapdragon 720G, Android 14, cerca de 3,4 GiB de RAM visíveis, modo avião.

### Tempo de resposta da IA

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="imagens/benchmarks/latencia-tablet-escuro.svg">
  <img src="imagens/benchmarks/latencia-tablet-claro.svg" alt="Tempo para a IA propor frases, p50 e p95: rodada 2 1,45 e 1,51 s; Q4_0 sem cache 799 ms e 1,10 s; com cache de prefixo 569 e 751 ms; vocabulário reduzido 649 e 902 ms; no app com memória da conversa 780 ms e 1,05 s." width="760">
</picture>

| Configuração | p50 | p95 |
|---|---|---|
| Rodada 2: Q4_K_M, prompt inteiro | 1,45 s | 1,51 s |
| Q4_0, mmap, sem cache de prefixo | 799 ms | 1,10 s |
| Q4_0, mmap, cache de prefixo | 569 ms | 751 ms |
| Q4_0, vocabulário reduzido | 649 ms | 902 ms |
| **No app, com memória da conversa** | **780 ms** | **1,05 s** |

As quatro primeiras linhas vêm da sonda nativa ([llm-benchmark-report.md](llm-benchmark-report.md)); a última, do app em uso ([llm-patient-pilot.md](llm-patient-pilot.md)). O contexto do app é maior, porque inclui as mensagens aprendidas. Enquanto a IA calcula, as palavras do motor lexical já estão na tela.

### Memória da IA

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="imagens/benchmarks/memoria-tablet-escuro.svg">
  <img src="imagens/benchmarks/memoria-tablet-claro.svg" alt="Memória própria da IA no tablet: rodada 2, total, 717 MB; Q4_0 com mmap e repack 424 MB; sem repack 66 MB; vocabulário reduzido 27 MB." width="760">
</picture>

| Configuração | Arquivo | Memória própria | Páginas do modelo (descartáveis) |
|---|---|---|---|
| Rodada 2: Q4_K_M, sem mmap | 373 MiB | 717 MB (total) | — |
| Q4_0, mmap, repack | 358 MiB | 424 MB | 361 MB |
| Q4_0, mmap, sem repack | 358 MiB | 66 MB | 362 MB |
| **Q4_0, vocabulário reduzido** | **241 MiB** | **27 MB** | **246 MB** |

Fonte: [llm-benchmark-report.md](llm-benchmark-report.md).

### Motor lexical

| Medida (SM-P619) | Resultado |
|---|---|
| Tempo por sugestão, p50 / p95 / máx (520 amostras, 2 execuções) | 11,7–12,2 ms / 20,1–20,5 ms / 24,4 ms |
| Memória retida pelo motor | ~1,2 MB de heap; PSS do processo +2,0 a 3,3 MB |
| Aquecimento | 0,38–1,0 s isolado; 1,0–3,3 s na partida a frio, junto com a voz |

Fonte: [predictive-communication-report.md](predictive-communication-report.md).

## Como reproduzir

- **Motor lexical:** `./gradlew :engine:prediction:test` (economia, em `PredictionEvaluationTest`); no tablet, `PredictionBenchmarkTest` (instrumentado).
- **IA:** a ordem completa está em [ml/README.md](../ml/README.md): `run_benchmark.py` no PC e `ml/device/run_probe.sh` no tablet.
- **Gráficos:** `python3 -I ml/scripts/plot_benchmarks.py`.
