"""
Expande um dicionário Hunspell (.dic + .aff) em todas as formas flexionadas (plurais, gêneros,
conjugações, prefixos). Só biblioteca padrão. Uso no desenvolvimento, para escolher o vocabulário
reduzido (trim_vocab.py); o dicionário não é redistribuído nem entra no app.

Suporta o subconjunto usado pelo pt_BR (VERO): FLAG UTF-8, PFX/SFX com produto cruzado,
condições simples e um nível de sufixos de continuação. Palavras marcadas com FORBIDDENWORD
são descartadas.

Uso: python3 -I ml/scripts/expand_hunspell.py ml/vendor/dict-ptbr/pt_BR ml/runs/vocab/ptbr-forms.txt
"""
from __future__ import annotations

import re
import sys


def parse_aff(path):
    rules = {}  # flag -> (kind, cross, [(strip, add, add_flags, cond_regex)])
    forbidden = None
    with open(path, encoding="utf-8", errors="replace") as f:
        lines = [l.rstrip("\n") for l in f]
    i = 0
    while i < len(lines):
        parts = lines[i].split()
        if len(parts) >= 2 and parts[0] == "FORBIDDENWORD":
            forbidden = parts[1]
        if len(parts) == 4 and parts[0] in ("PFX", "SFX") and parts[2] in ("Y", "N") and parts[3].isdigit():
            kind, flag, cross, n = parts[0], parts[1], parts[2] == "Y", int(parts[3])
            entries = []
            for line in lines[i + 1:i + 1 + n]:
                p = line.split()
                if len(p) < 4 or p[0] != kind:
                    continue
                strip = "" if p[2] == "0" else p[2]
                add, _, add_flags = p[3].partition("/")
                add = "" if add == "0" else add
                cond = p[4] if len(p) > 4 else "."
                rx = re.compile(("^" + cond) if kind == "PFX" else (cond + "$"))
                entries.append((strip, add, add_flags, rx))
            rules.setdefault(flag, (kind, cross, []))[2].extend(entries)
            i += n
        i += 1
    return rules, forbidden


def apply(word, flag, rules, kind):
    out = []
    r = rules.get(flag)
    if not r or r[0] != kind:
        return out
    for strip, add, add_flags, rx in r[2]:
        if not rx.search(word):
            continue
        if kind == "SFX":
            if strip and not word.endswith(strip):
                continue
            out.append((word[: len(word) - len(strip)] + add, add_flags))
        else:
            if strip and not word.startswith(strip):
                continue
            out.append((add + word[len(strip):], add_flags))
    return out


def expand(word, flags, rules):
    forms = {word}
    suffixed = []
    for fl in flags:
        for w, cont in apply(word, fl, rules, "SFX"):
            suffixed.append((w, fl))
            forms.add(w)
            for c in cont:  # sufixo de continuação (um nível)
                for w2, _ in apply(w, c, rules, "SFX"):
                    forms.add(w2)
    for fl in flags:
        r = rules.get(fl)
        if not r or r[0] != "PFX":
            continue
        for w, _ in apply(word, fl, rules, "PFX"):
            forms.add(w)
        if r[1]:
            for w, sfl in suffixed:
                if rules[sfl][1]:
                    for w2, _ in apply(w, fl, rules, "PFX"):
                        forms.add(w2)
    return forms


def main():
    base, out_path = sys.argv[1], sys.argv[2]
    rules, forbidden = parse_aff(base + ".aff")
    forms = set()
    with open(base + ".dic", encoding="utf-8", errors="replace") as f:
        next(f)
        for line in f:
            entry = line.strip().split("\t")[0].split(" ")[0]
            if not entry:
                continue
            word, _, flags = entry.partition("/")
            if forbidden and forbidden in flags:
                continue
            forms |= expand(word, flags, rules)
    forms = sorted(w for w in forms if w and not w.startswith("-"))
    with open(out_path, "w", encoding="utf-8") as f:
        f.write("\n".join(forms) + "\n")
    print(f"{len(forms)} formas")


if __name__ == "__main__":
    main()
