"""
Converte o modelo com vocabulário reduzido (trim_vocab.py) para GGUF.

O conversor do llama.cpp identifica o pré-tokenizador pelo hash da tokenização de um texto de
teste; com o vocabulário reduzido o hash muda. O pré-tokenizador continua o do Qwen2/3
(mesma regex), então ele é fixado aqui como "qwen2".
Uso: ml/.venv/bin/python ml/device/convert_trimmed.py <dir_modelo> <saida.gguf>
"""
import sys
from pathlib import Path

LLAMA = Path(__file__).resolve().parents[1] / "vendor/llama.cpp"
sys.path.insert(0, str(LLAMA / "gguf-py"))
sys.path.insert(0, str(LLAMA))

import conversion.base as base  # noqa: E402

base.TextModel.get_vocab_base_pre = lambda self, tokenizer: "qwen2"

import convert_hf_to_gguf  # noqa: E402

sys.argv = ["convert_hf_to_gguf.py", sys.argv[1], "--outtype", "f16", "--outfile", sys.argv[2]]
convert_hf_to_gguf.main()
