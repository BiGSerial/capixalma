"""
Filtro de contrato aplicado FORA do modelo (docs/roadmap/llm-prediction-preparation.md).

Regras determinísticas e simples, para portar depois para Kotlin no app: uma sugestão que
inventa alarme/socorro, nome, número, lacuna ("[Nome]"), repete em laço, ecoa o prompt,
altera o texto confirmado ou foge do idioma nunca é exibida. Usa só o rascunho: os
metadados do conjunto (`expect`) não são visíveis aqui.
"""
from __future__ import annotations

import re

from .engines import Timed
from .metrics import flags


def allowed(draft: str, applied: str) -> bool:
    return not flags(draft, applied)


class Filtered(Timed):
    def __init__(self, inner: Timed, name: str):
        super().__init__()
        self.inner, self.name = inner, name
        self.shown = self.removed = 0

    def _suggest(self, text: str, k: int) -> list[str]:
        out = []
        for c in self.inner.suggest(text, k * 2):
            if allowed(text, c):
                out.append(c)
            else:
                self.removed += 1
        self.shown += min(len(out), k)
        return out[:k]


def _key(text: str) -> str:
    return re.sub(r"\W+", " ", text.lower()).strip()


class Hybrid(Timed):
    """
    Lexical preenche a tela na hora; o LLM (já filtrado) ocupa só `llm_slots` posições,
    de preferência com expressões de 2+ palavras, que o lexical não oferece.
    """

    def __init__(self, lexical: Timed, llm: Timed, name: str, llm_share: float = 0.25):
        super().__init__()
        self.lexical, self.llm, self.name, self.llm_share = lexical, llm, name, llm_share

    def _suggest(self, text: str, k: int) -> list[str]:
        slots = max(1, round(k * self.llm_share))
        base = text.rstrip(" ")
        llm = self.llm.suggest(text, k)
        multi = [c for c in llm if len(c[len(base):].split()) >= 2]
        picked = (multi + [c for c in llm if c not in multi])[:slots]
        out, seen = [], set()
        for c in picked + self.lexical.suggest(text, k):
            key = _key(c)
            if key not in seen:
                seen.add(key)
                out.append(c)
        return out[:k]
