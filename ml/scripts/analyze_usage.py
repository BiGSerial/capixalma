"""Resume os registros de toques do protótipo (app/.../usage/UsageRecorder.kt).

Responde: quanto custa cada mensagem, onde estão os toques que podem ser evitados
(frases ignoradas, desfazer após frase, apagar, teclado) e quais posições da grade são usadas.
Só lê números; os arquivos não contêm texto.
"""
from __future__ import annotations

import argparse
import json
import statistics
from collections import Counter
from pathlib import Path

KINDS = {"L": "palavra", "N": "frase", "T": "tecla", "A": "apagar", "D": "desfazer", "P": "pontuação"}


def pct(a: float, b: float) -> str:
    return f"{100 * a / b:.0f}%" if b else "-"


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("files", nargs="+", type=Path)
    args = ap.parse_args()
    msgs, lost, cleared, quick = [], 0, 0, 0
    for f in args.files:
        d = json.loads(f.read_text())
        msgs += d["mensagens"]
        lost += d["toques_perdidos"]
        cleared += d["mensagens_apagadas"]
        quick += d["falas_rapidas"]
    if not msgs:
        print("nenhuma mensagem falada")
        return
    taps = [t for m in msgs for t in m["toques"]]
    kinds = Counter(t[0] for t in taps)
    chars = sum(m["caracteres"] for m in msgs)
    words = sum(m["palavras"] for m in msgs)
    print(f"mensagens faladas: {len(msgs)}  apagadas: {cleared} ({lost} toques perdidos)  falas rápidas: {quick}")
    print(f"toques: {len(taps)}  por mensagem: mediana {statistics.median(len(m['toques']) for m in msgs)}  "
          f"por palavra: {len(taps) / max(words, 1):.2f}  economia vs teclado: {pct(chars - len(taps), chars)}")
    print("tipos:", ", ".join(f"{KINDS[k]} {v} ({pct(v, len(taps))})" for k, v in kinds.most_common()))
    # Toques evitáveis: corrigir (apagar/desfazer) e frases que não foram usadas quando estavam visíveis.
    undo_after_phrase = sum(1 for m in msgs for a, b in zip(m["toques"], m["toques"][1:]) if a[0] == "N" and b[0] in "DA")
    ignored = sum(1 for t in taps if t[0] in "LT" and t[3] > 0)
    phrase_words = sum(t[2] for t in taps if t[0] == "N")
    print(f"correções: {kinds['A'] + kinds['D']} ({pct(kinds['A'] + kinds['D'], len(taps))});"
          f" desfazer/apagar logo após frase: {undo_after_phrase} de {kinds['N']} frases")
    print(f"frases visíveis mas ignoradas: {ignored} toques; palavras vindas de frases: {phrase_words} de {words}"
          f" ({pct(phrase_words, words)})")
    gaps = Counter()
    for k in KINDS:
        g = [t[4] / 10 for t in taps if t[0] == k and t[4] > 0]
        if g:
            gaps[k] = statistics.median(g)
    print("intervalo mediano antes do toque (s):", ", ".join(f"{KINDS[k]} {v:.1f}" for k, v in gaps.items()))
    print("tempo por mensagem (s): mediana", statistics.median(m["decimos"] / 10 for m in msgs))
    slots = Counter(t[1] for t in taps if t[1] >= 0)
    print("posições da grade (toques):", dict(sorted(slots.items())))


if __name__ == "__main__":
    main()
