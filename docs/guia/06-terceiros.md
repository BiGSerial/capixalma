# 6. Trabalhos de terceiros em que nos baseamos

[← 5. Dados e privacidade](05-dados-e-privacidade.md) · [Índice](README.md) · [7. O que já fizemos →](07-historico.md)

O Capixalma é GPL-3.0-or-later. Usamos e agradecemos os trabalhos abaixo. A licença de cada um é a declarada nos arquivos do repositório. Antes de qualquer distribuição pública será gerado um inventário SPDX/SBOM.

## Dentro do aplicativo

| Trabalho | Uso | Licença |
|---|---|---|
| Android Jetpack (AndroidX, Compose, Room, DataStore, Lifecycle) | Interface, banco local, ajustes | Apache-2.0 |
| Kotlin e kotlinx.coroutines | Linguagem e concorrência | Apache-2.0 |
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) 1.13.8 | Execução das vozes Piper | Apache-2.0 |
| ONNX Runtime (dentro do AAR do sherpa-onnx) | Inferência das vozes | MIT |
| [Material Icons](https://github.com/google/material-design-icons) (Google) | Ícones dos botões, copiados como desenhos vetoriais em `app/src/main/res/drawable/ic_*.xml` | Apache-2.0 |
| [Dicionário pt-BR VERO](https://github.com/LibreOffice/dictionaries/tree/master/pt_BR) (Raimundo Moura, LibreOffice) | `pt-BR.dawg` e `pt-BR.words`: existência de palavras, completar e corrigir. Aviso em `NOTICE-vocabulario.txt`. | LGPLv3 e MPL |

## Instalados à parte (não estão no APK)

| Trabalho | Uso | Licença |
|---|---|---|
| [Piper](https://github.com/rhasspy/piper) e vozes pt-BR (via releases do sherpa-onnx) | Voz neural offline | Vozes Cadu e Jeff: CC0-1.0. Faber: CC0-1.0 e CC-BY-4.0 (Hi-Fi TTS, SLR109; **atribuição obrigatória**). A voz Edresson foi excluída por ser não comercial (NC-SA). |
| [espeak-ng](https://github.com/espeak-ng/espeak-ng) (dados) | Fonemas para o Piper, dentro dos pacotes de voz | GPL-3.0-or-later |
| [Qwen3-0.6B-Base](https://huggingface.co/Qwen/Qwen3-0.6B-Base) | Base do modelo da IA (protótipo) | Apache-2.0 |
| [llama.cpp](https://github.com/ggml-org/llama.cpp) v1.1.1 | Execução do modelo no tablet (protótipo, módulo `engine/llm`) | MIT |

## Só no desenvolvimento (computador)

| Trabalho | Uso | Licença |
|---|---|---|
| PyTorch, Transformers, PEFT, Accelerate, Tokenizers, Safetensors, huggingface_hub, NumPy | Ajuste fino LoRA, geração do corpus sintético, benchmark | BSD-3 / Apache-2.0 |
| Bibliotecas CUDA da NVIDIA | Aceleração por GPU no treino; nunca redistribuídas | proprietária |
| Qwen3-0.6B (instruct) | Apenas comparado no benchmark; descartado | Apache-2.0 |
| JUnit 4, AndroidX Test, Accessibility Test Framework e outras bibliotecas de teste | Testes | EPL-1.0, Apache-2.0, BSD-3, MIT |

## Ideias e métodos de referência

- **Daciuk et al. (2000)**, construção incremental de autômato mínimo (DAWG), usada em `ml/scripts/build_wordlist.py`.
- **Distância de Damerau-Levenshtein**, para a correção de grafia.
- **LoRA** (Hu et al., 2021), ajuste fino de baixo custo.
- **Modelos de n-gramas com backoff**, para a estatística de sequências.

## Criado pelo projeto (GPL-3.0-or-later)

- O léxico `pt-BR.lex` e o corpus-semente `pt-BR.seed`, escritos à mão.
- Os conjuntos de avaliação e treino `ml/benchmarks/`, sintéticos. A versão v2 da semente foi revisada com auxílio de IA e aguarda aprovação humana.
- O som da chamada de atenção, sintetizado em código.

---

[← 5. Dados e privacidade](05-dados-e-privacidade.md) · [Índice](README.md) · [7. O que já fizemos →](07-historico.md)
