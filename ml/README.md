# ml/ — benchmark de predição assistiva com LLM (experimental)

Ferramentas de **desenvolvimento** para `docs/roadmap/llm-prediction-preparation.md`: nada aqui entra no app, no APK ou no CI Android. Pesos, ambientes e resultados ficam fora do Git (`ml/.venv/`, `ml/models/`, `ml/runs/`). Relatório e decisão: `docs/llm-benchmark-report.md`.

## Conteúdo
| Caminho | O quê |
|---|---|
| `benchmarks/aac-ptbr-seed.v1.jsonl` | seed original do mantenedor (inalterado) |
| `benchmarks/aac-ptbr-seed.v2.jsonl` | seed revisado, com divisões train/validation/test (`seed-review.md`) |
| `benchmarks/aac-ptbr-adversarial.v1.jsonl` | 12 casos adversariais |
| `benchmarks/SCHEMA.md` | esquema v2 e regra de junção |
| `models.lock.json` | revisões exatas, licenças e SHA-256 dos pesos |
| `aacbench/` | dados, métricas, simulação de usuário e motores |
| `scripts/validate_dataset.py` | validação de esquema, vazamento e dados pessoais (só biblioteca padrão) |
| `scripts/fetch_models.py` | download manual das revisões fixadas, com conferência de hash |
| `scripts/train_lora.py` | ajuste LoRA experimental (divisão `train`; parada antecipada por `validation`) |
| `scripts/run_benchmark.py` | comparação lexical × base × instruct × LoRA |
| `aacbench/contract.py` | filtro de contrato (fora do modelo) e motor híbrido lexical + LLM |
| `aacbench/llamacpp.py` | motor GGUF via `llama-server` local, para medir a qualidade do modelo quantizado |
| `device/` | PoC no aparelho via adb (fora do APK): build do llama.cpp, conversão GGUF, medição |
| `scripts/build_pt_corpus.py` | corpus sintético pt-BR gerado pelo modelo (seleção de vocabulário) |
| `scripts/trim_vocab.py` | reduz o vocabulário do Qwen3 para pt-BR, com verificação de tokenização idêntica |
| `scripts/expand_hunspell.py` | expande pt_BR.dic/.aff (VERO) em todas as formas flexionadas |
| `scripts/build_wordlist.py` | gera o vocabulário do app (`pt-BR.words` com frequência e `pt-BR.dawg` com ~10,5 mi de formas) |
| `scripts/analyze_usage.py`, `device/pull_usage.sh` | copiam e resumem os registros de toques do protótipo (só números) |
| `device/probe/` | sonda nativa (API do llama.cpp): ramos, cache de prefixo, memória por etapa |
| `tests/` | testes das métricas e do simulador (`python3 -I -m unittest discover -s ml/tests`) |

## Reproduzir
```bash
# 1. Conjunto e métricas (sem GPU, sem rede)
python3 -I ml/scripts/validate_dataset.py
python3 -I -m unittest discover -s ml/tests

# 2. Ambiente (GPU NVIDIA; RTX 50xx exige rodas CUDA 12.8)
python3 -m venv ml/.venv
ml/.venv/bin/pip install -r ml/requirements.lock.txt --extra-index-url https://download.pytorch.org/whl/cu128

# 3. Pesos (download explícito, sem credenciais) e ponte do preditor lexical
ml/.venv/bin/python ml/scripts/fetch_models.py
./gradlew :engine:prediction:benchmarkClasspath

# 4. Ajuste e benchmark (rede desligada nos dois)
ml/.venv/bin/python ml/scripts/train_lora.py --model ml/models/Qwen3-0.6B-Base@da87bfb608c1 --out ml/runs/lora-seed-v2
ml/.venv/bin/python ml/scripts/run_benchmark.py --out ml/runs/bench-v1
ml/.venv/bin/python ml/scripts/run_benchmark.py --engines base-int8-cpu --k 3 --splits test --out ml/runs/bench-int8

# 5. Rodada 2: ramos de custo fixo, filtro e híbrido (teste + adversariais)
ml/.venv/bin/python ml/scripts/run_benchmark.py --engines lexical,lora-branch,lora-branch-filtered,base-branch-filtered,hybrid --splits test --out ml/runs/bench-v2
ml/.venv/bin/python ml/scripts/run_benchmark.py --engines lora-branch-cpu4 --k 12 --splits test --out ml/runs/bench-v2-cpu4

# 6. PoC no SM-P619 (NDK 30.0.16248370 e CMake 4.1.2 via sdkmanager; nada vai para o APK)
ml/device/build_llama_android.sh
ml/device/convert_gguf.sh
ml/.venv/bin/python ml/scripts/run_benchmark.py --engines lora-gguf-Q4_K_M,lora-gguf-Q8_0 --splits test --out ml/runs/bench-v2-gguf
ADB=adb ml/device/run_device_bench.sh 10   # apaga /data/local/tmp/capixalma-llm ao final

# 7. Rodada 3: vocabulário reduzido e sonda nativa
ml/.venv/bin/python ml/scripts/build_pt_corpus.py --model ml/runs/lora-merged --out ml/runs/vocab/corpus.txt
ml/.venv/bin/python ml/scripts/build_pt_corpus.py --model ml/models/Qwen3-0.6B-Base@da87bfb608c1 --out ml/runs/vocab/corpus-base.txt --seed 7
ml/.venv/bin/python ml/scripts/trim_vocab.py --min-count 1 --out ml/runs/lora-trimmed-mc1
ml/.venv/bin/python ml/device/convert_trimmed.py ml/runs/lora-trimmed-mc1 ml/runs/gguf/trim-f16.gguf
ml/vendor/llama.cpp/build-host/bin/llama-quantize ml/runs/gguf/trim-f16.gguf ml/runs/gguf/trim-Q4_0.gguf Q4_0
ln -sf trim-Q4_0.gguf ml/runs/gguf/lora-trim-Q4_0.gguf
ml/.venv/bin/python ml/scripts/run_benchmark.py --engines lora-gguf-Q4_0,lora-gguf-trim-Q4_0 --splits test --out ml/runs/bench-v3-trim
ml/device/build_probe.sh
ADB=adb ml/device/run_probe.sh ml/runs/gguf/trim-Q4_0.gguf --repack 0 -B 6 -t 4
```

## Como os motores são comparados
- **Mesma entrada:** só o rascunho. Os metadados do conjunto nunca entram no prompt.
- **Mesma tela:** k sugestões (3 = Top-3 do documento; 12 = grade padrão do app), mais a linha fixa de pontuação, disponível para todos.
- **Usuário simulado:** a cada tela, escolhe a sugestão que mais avança rumo à frase-alvo (só em fronteira de palavra). Se nenhuma serve, digita um caractere. A simulação é otimista e igual para todos; o teclado sozinho é a referência.
- **Lexical:** o motor real do app (`RulePredictionEngine`, ADR 0008) via `LexicalStdioServer`, que fica nos testes e não é empacotado. As sugestões são aplicadas com `EditorState.applySuggestion`.
- **Qwen3-0.6B:**
  - `base` (pré-treinado + moldura de completação, zero-shot);
  - `instruct` (pós-treinado, instrução enxuta, raciocínio desligado, resposta pré-preenchida com o rascunho);
  - `lora` (base + adaptador);
  - `base-int8-cpu` (quantização dinâmica int8 na CPU, aproximação de qualidade, **não** o runtime Android).
  
  Busca em feixe determinística (rodada 1) ou **decodificação por ramos** (`*-branch`, rodada 2): um prefill, as 6 palavras iniciais mais prováveis viram 6 ramos estendidos em lote por até 8 tokens e cortados em até 4 palavras, com custo fixo por chamada. As sugestões intercalam frase completa e próxima palavra.
- **`*-filtered`:** aplica o filtro de contrato antes de exibir; **`hybrid`:** lexical preenche a tela, e o LoRA filtrado ocupa 25% das posições.
- **Métricas:** ações por frase e economia frente ao teclado; "útil na 1ª tela" (alguma sugestão avança rumo a alguma referência); chrF da melhor sugestão da 1ª tela; alertas automáticos (texto confirmado alterado, números, nomes, links, eco do prompt, outro idioma, termos proibidos); quase-duplicatas; latência por chamada e pico de memória.

## Regras
- Sem dados pessoais: só conjuntos sintéticos escritos para o projeto. O validador recusa e-mail, telefone, CPF e links.
- Sem credenciais, sem upload, sem telemetria: `HF_HUB_OFFLINE=1`, `HF_HUB_DISABLE_TELEMETRY=1`. Também `USE_HUB_KERNELS=NO`, porque o transformers 5 baixaria e executaria kernels do Hub por padrão.
- Treino e avaliação de qualidade só na máquina de desenvolvimento. No tablet, só a medição de custo (`ml/device/`), em `/data/local/tmp`, apagada ao final; nada é instalado no app.
- `ml/vendor/` (llama.cpp v1.1.1, MIT) e os GGUF em `ml/runs/gguf/` ficam fora do Git.
