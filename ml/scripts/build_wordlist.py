"""Gera o vocabulário pt-BR do motor lexical (engine/prediction):

- ``pt-BR.words``: palavras com contagem, para completar e corrigir (ordem de frequência).
  Só entra palavra que existe no dicionário (formas expandidas do VERO/LibreOffice) e que
  aparece nos corpora sintéticos de conversa (ml/scripts/build_pt_corpus.py) ou no
  corpus-semente do app, mais uma pequena lista de termos do dia a dia ausentes do dicionário.
- ``pt-BR.dawg``: autômato mínimo (DAWG) com todas as formas do dicionário, em minúsculas,
  para dizer se uma palavra existe (grafia), inclusive as raras.

Dados derivados do dicionário VERO (LGPLv3/MPL): ver o NOTICE gerado ao lado dos recursos.

Uso: python ml/scripts/build_wordlist.py [--forms runs/vocab/ptbr-forms.txt] [--out <dir>]
"""
from __future__ import annotations

import argparse
import collections
import re
import struct
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "engine/prediction/src/main/resources/br/com/capixalma/engine/prediction"
WORD = re.compile(r"[^\W\d_]+(?:-[^\W\d_]+)*")

# Termos do dia a dia que o dicionário não traz (estrangeirismos e marcas comuns em conversa).
EXTRA = """ok e-mail email whatsapp zap internet wi-fi wifi site app aplicativo celular tablet
youtube instagram facebook google netflix pix uber delivery online show shopping playlist
futebol covid fisio fono home office"""

PT_CHARS = set("abcdefghijklmnopqrstuvwxyzáàâãéêíóôõúüç-")


def portuguese(word: str) -> bool:
    return all(c in PT_CHARS for c in word)


class Dawg:
    """Construção incremental de autômato mínimo (Daciuk et al., 2000) com entrada ordenada."""

    def __init__(self) -> None:
        self.nodes: list[dict[str, int] | None] = [{}]
        self.final: list[bool] = [False]
        self.register: dict[tuple, int] = {}
        self.unchecked: list[tuple[int, str, int]] = []
        self.previous = ""

    def _new(self) -> int:
        self.nodes.append({})
        self.final.append(False)
        return len(self.nodes) - 1

    def insert(self, word: str) -> None:
        assert word > self.previous, (word, self.previous)
        common = 0
        for a, b in zip(word, self.previous):
            if a != b:
                break
            common += 1
        self._minimize(common)
        node = self.unchecked[-1][2] if self.unchecked else 0
        for ch in word[common:]:
            nxt = self._new()
            self.nodes[node][ch] = nxt
            self.unchecked.append((node, ch, nxt))
            node = nxt
        self.final[node] = True
        self.previous = word

    def _signature(self, node: int) -> tuple:
        return (self.final[node], tuple(sorted(self.nodes[node].items())))

    def _minimize(self, down_to: int) -> None:
        while len(self.unchecked) > down_to:
            parent, ch, child = self.unchecked.pop()
            sig = self._signature(child)
            existing = self.register.get(sig)
            if existing is not None:
                self.nodes[parent][ch] = existing
                self.nodes[child] = None  # duplicado: libera a memória (o índice não é reutilizado)
            else:
                self.register[sig] = child

    def finish(self) -> None:
        self._minimize(0)

    def serialize(self) -> bytes:
        """Formato: 'CXDG' v1 | nós | arestas | finais (bits) | início de cada nó (n+1 ints) | caractere (u16) | destino (int)."""
        order: dict[int, int] = {}
        stack = [0]
        while stack:  # numeração só dos nós alcançáveis
            n = stack.pop()
            if n in order:
                continue
            order[n] = len(order)
            stack.extend(self.nodes[n].values())
        ids = sorted(order, key=order.get)
        starts, chars, targets = [0], [], []
        finals = bytearray((len(ids) + 7) // 8)
        for i, n in enumerate(ids):
            if self.final[n]:
                finals[i // 8] |= 1 << (i % 8)
            for ch, t in sorted(self.nodes[n].items()):
                chars.append(ord(ch))
                targets.append(order[t])
            starts.append(len(chars))
        out = bytearray(b"CXDG")
        out += struct.pack(">iii", 1, len(ids), len(chars))
        out += finals
        out += struct.pack(f">{len(starts)}i", *starts)
        out += struct.pack(f">{len(chars)}H", *chars)
        out += struct.pack(f">{len(targets)}i", *targets)
        return bytes(out)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--forms", type=Path, default=ROOT / "ml/runs/vocab/ptbr-forms.txt")
    ap.add_argument("--corpora", nargs="*", type=Path, default=[ROOT / f"ml/runs/vocab/{n}.txt" for n in ("corpus", "corpus-base", "corpus-contexts", "corpus-topics")])
    ap.add_argument("--min-count", type=int, default=2)
    ap.add_argument("--no-hyphen", dest="hyphen", action="store_false", help="exclui formas com hífen (ênclises: ajude-me)")
    ap.add_argument("--out", type=Path, default=RES)
    ap.add_argument("--version", default=time.strftime("%Y.%m.0"))
    args = ap.parse_args()

    started = time.time()
    forms: set[str] = set()
    with args.forms.open(encoding="utf-8") as f:
        for line in f:
            w = line.rstrip("\n").lower()
            if not w or "." in w or (not args.hyphen and "-" in w) or not portuguese(w):
                continue
            forms.add(w)
    extra = set(EXTRA.split())
    forms |= extra
    print(f"formas: {len(forms)} ({time.time() - started:.0f}s)", file=sys.stderr)

    counts: collections.Counter[str] = collections.Counter()
    for path in args.corpora:
        with path.open(encoding="utf-8") as f:
            for line in f:
                counts.update(w.lower() for w in WORD.findall(line))
    seed = (RES / "pt-BR.seed").read_text(encoding="utf-8")
    seed_words = {w.lower() for line in seed.splitlines() if not line.startswith(("#", "@")) for w in WORD.findall(line)}
    words = {w: c for w, c in counts.items() if c >= args.min_count and w in forms}
    for w in seed_words | extra:
        if w in forms:
            words[w] = max(words.get(w, 0), args.min_count)
    missing_seed = sorted(w for w in seed_words if w not in forms)
    if missing_seed:
        print("aviso: palavras do corpus-semente fora do dicionário:", missing_seed, file=sys.stderr)
    print(f"palavras com frequência: {len(words)}", file=sys.stderr)

    args.out.mkdir(parents=True, exist_ok=True)
    header = [
        "# Vocabulário pt-BR do Capixalma: palavra<TAB>contagem.",
        "# Gerado por ml/scripts/build_wordlist.py. Palavras do dicionário VERO (LGPLv3/MPL, ver NOTICE-vocabulario.txt)",
        "# contadas em corpora sintéticos de conversa gerados pelo projeto. Sem dados pessoais.",
        "@format=1",
        f"@version={args.version}",
    ]
    ordered = sorted(words.items(), key=lambda kv: (-kv[1], kv[0]))
    (args.out / "pt-BR.words").write_text("\n".join(header + [f"{w}\t{c}" for w, c in ordered]) + "\n", encoding="utf-8")

    dawg = Dawg()
    for w in sorted(forms):
        dawg.insert(w)
    dawg.finish()
    blob = dawg.serialize()
    (args.out / "pt-BR.dawg").write_bytes(blob)
    nodes, edges = struct.unpack(">ii", blob[8:16])
    print(f"dawg: {nodes} nós, {edges} arestas, {len(blob) / 1e6:.2f} MB ({time.time() - started:.0f}s)", file=sys.stderr)

    (args.out / "NOTICE-vocabulario.txt").write_text(
        "pt-BR.words e pt-BR.dawg derivam do dicionário pt-BR do projeto VERO (LibreOffice/dictionaries,\n"
        "pt_BR.dic e pt_BR.aff), licenciado sob GNU LGPL versão 3 e Mozilla Public License.\n"
        "Formas expandidas por ml/scripts/expand_hunspell.py; frequências contadas em corpora\n"
        "sintéticos do projeto (ml/scripts/build_pt_corpus.py). Fonte: https://github.com/LibreOffice/dictionaries/tree/master/pt_BR\n",
        encoding="utf-8",
    )


if __name__ == "__main__":
    main()
