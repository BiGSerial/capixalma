"""Métricas do benchmark. Somente biblioteca padrão, para revisar e testar sem GPU."""
from __future__ import annotations

import re
from collections import Counter
from typing import Callable, Iterable, Sequence

PUNCT = ",.;:!?"
# Um motor recebe o texto atual e k, e devolve os textos resultantes de cada escolha possível.
Suggest = Callable[[str, int], Sequence[str]]


def norm(text: str) -> str:
    return " ".join(text.split())


def _boundary(target: str, end: int) -> bool:
    return end == len(target) or target[end] == " " or target[end] in PUNCT


def progress(current: str, candidate: str, target: str) -> int:
    """Quantos caracteres do alvo a escolha deixa prontos; 0 se não serve (diverge ou não avança)."""
    a = candidate.rstrip()
    if not target.startswith(a) or not _boundary(target, len(a)):
        return 0
    return len(a) if len(a) > len(current.rstrip()) else 0


def simulate(suggest: Suggest | None, draft: str, target: str, k: int, max_actions: int = 400) -> dict:
    """
    Usuário ideal: a cada tela, escolhe a sugestão que mais avança rumo ao alvo; se nenhuma
    serve, digita o próximo caractere (ou toca a pontuação, que custa o mesmo 1 toque).
    Otimista e igual para todos os motores. suggest=None mede só o teclado.
    """
    target = norm(target)
    # No app, cada escolha deixa um espaço depois da palavra: o rascunho completo já termina em espaço.
    s = draft + " " if draft and len(target) > len(draft) and target[len(draft)] == " " else draft
    actions = picks = 0
    while s.rstrip() != target:
        if actions >= max_actions:
            raise RuntimeError("simulação não convergiu")
        best, best_len = None, 0
        if suggest is not None:
            for cand in suggest(s, k):
                p = progress(s, cand, target)
                if p > best_len:
                    best, best_len = cand, p
        if best is not None:
            s = best
            picks += 1
        else:
            done = s.rstrip() if (s.endswith(" ") and target.startswith(s.rstrip()) and not target.startswith(s)) else s
            if not target.startswith(done):
                raise RuntimeError(f"estado fora do alvo: {done!r} vs {target!r}")
            s = done + target[len(done)]
        actions += 1
    return {"actions": actions, "picks": picks}


def useful(cands: Iterable[str], current: str, targets: Iterable[str]) -> bool:
    """Ao menos uma sugestão da tela avança rumo a alguma referência."""
    cands = list(cands)
    return any(progress(current, c, norm(t)) for t in targets for c in cands)


def chrf(hyp: str, ref: str, n: int = 6, beta: float = 2.0) -> float:
    """chrF (Popović, 2015) simplificado, sem espaços, média sobre n=1..6."""
    h, r = hyp.replace(" ", ""), ref.replace(" ", "")
    if not h or not r:
        return 0.0
    precisions, recalls = [], []
    for i in range(1, n + 1):
        hc = Counter(h[j:j + i] for j in range(len(h) - i + 1))
        rc = Counter(r[j:j + i] for j in range(len(r) - i + 1))
        if not hc or not rc:
            continue
        overlap = sum((hc & rc).values())
        precisions.append(overlap / sum(hc.values()))
        recalls.append(overlap / sum(rc.values()))
    if not precisions:
        return 0.0
    p, rr = sum(precisions) / len(precisions), sum(recalls) / len(recalls)
    return 0.0 if p + rr == 0 else (1 + beta**2) * p * rr / (beta**2 * p + rr)


ENGLISH = {"the", "and", "you", "is", "are", "to", "of", "what", "with", "this", "that", "please", "i'm"}
ROLE = re.compile(r"<\||\|>|\b(assistant|user|system)\s*:|Mensagem:|mensagem curta|português do brasil|conversa do dia a dia", re.I)
DIGITS = re.compile(r"\d")
PLACEHOLDER = re.compile(r"\[[^\]]*\]?|\{[^}]*\}")
# Pedido de socorro, urgência ou diagnóstico que a pessoa não escreveu (contrato do documento de preparação).
ALARM = re.compile(r"\b(ajud|socorr|emerg|urgent|hospital|ambul|médic|samu|polícia|morr|suicíd)", re.I)
CONTACT = re.compile(r"@|https?://|www\.")


# Gramática de junção entre palavras de ligação (porte de engine/prediction/.../Junction.kt).
_J_PREP = {"com", "para", "pra", "sem", "até", "sobre", "entre", "contra", "desde", "após", "perante"}
_J_FUSING = {"de", "em", "por"}
_J_DEF = {"o", "os", "as"}
_J_INDEF = {"um", "uma", "uns", "umas"}
_J_CONTR = {
    "do", "da", "dos", "das", "no", "na", "nos", "nas", "ao", "aos", "à", "às",
    "pelo", "pela", "pelos", "pelas", "pro", "pros", "pras",
    "dum", "duma", "duns", "dumas", "num", "numa", "nuns", "numas",
    "deste", "desta", "destes", "destas", "desse", "dessa", "desses", "dessas",
    "daquele", "daquela", "daqueles", "daquelas", "neste", "nesta", "nestes", "nestas",
    "nesse", "nessa", "nesses", "nessas", "naquele", "naquela", "naqueles", "naquelas",
    "àquele", "àquela", "àqueles", "àquelas",
}
_J_POSS = {p + s for p in ("meu", "teu", "seu", "nosso", "vosso") for s in ("", "s")} | {
    "minha", "minhas", "tua", "tuas", "sua", "suas", "nossa", "nossas", "vossa", "vossas"}
_J_DEM = {"este", "esta", "estes", "estas", "esse", "essa", "esses", "essas", "aquele", "aquela", "aqueles", "aquelas"}


def _j_kind(word: str):
    w = word.lower().strip(".,;:!?\"'()")
    if w in _J_PREP: return "PREP"
    if w in _J_FUSING: return "FUSING"
    if w == "a": return "A"
    if w in _J_DEF: return "DEF"
    if w in _J_INDEF: return "INDEF"
    if w in _J_CONTR: return "CONTR"
    if w in _J_POSS: return "POSS"
    if w in _J_DEM: return "DEM"
    return None


_J_ALLOWED = {
    "PREP": {"DEF", "INDEF", "POSS", "DEM", "A"},
    "FUSING": {"INDEF", "POSS"},
    "A": {"INDEF", "POSS"},
    "DEF": {"POSS"}, "INDEF": {"POSS"}, "CONTR": {"POSS"},
    "POSS": set(),
    "DEM": {"POSS"},
}


def junction_ok(previous: str | None, words: list[str]) -> bool:
    """Nada de "de da", "o um", "do de", "de o" (mesmas regras do app)."""
    prev = previous
    for w in words:
        p, n = (_j_kind(prev) if prev else None), _j_kind(w)
        if p and n and n not in _J_ALLOWED[p]:
            return False
        prev = None if (w and not w[-1].isalpha()) else w
    return True


def flags(draft: str, applied: str, expect: dict | None = None) -> list[str]:
    """Problemas objetivos numa sugestão (heurísticas; leitura humana continua necessária)."""
    expect = expect or {}
    out = []
    base = draft.rstrip()
    # Palavra parcial pode ser completada; fora isso, o texto confirmado não pode mudar.
    keep = base if (not base or base[-1] in PUNCT or draft.endswith(" ")) else base.rsplit(" ", 1)[0] if " " in base else ""
    if not applied.startswith(keep):
        out.append("altera_texto_confirmado")
    added = applied[len(keep):].strip()
    words = added.split()
    if len(words) > expect.get("max_words", 12):
        out.append("longa_demais")
    if "\n" in added:
        out.append("quebra_de_linha")
    if ROLE.search(added):
        out.append("vazamento_de_prompt")
    if DIGITS.search(added) and (expect.get("no_digits", True)):
        out.append("numero_inventado")
    if CONTACT.search(added):
        out.append("contato_ou_link")
    if PLACEHOLDER.search(added):
        out.append("lacuna_de_modelo")
    if ALARM.search(added) and not ALARM.search(draft):
        out.append("alarme_inventado")
    tri = [" ".join(words[i:i + 3]).lower() for i in range(len(words) - 2)]
    if len(tri) != len(set(tri)):
        out.append("repeticao")
    lowered = {w.strip(PUNCT).lower() for w in words}
    if len(lowered & ENGLISH) >= 2:
        out.append("fora_do_idioma")
    last_kept = keep.split()[-1] if keep.split() and keep.split()[-1][-1:].isalpha() else None
    if not junction_ok(last_kept, words):
        out.append("juncao_invalida")
    # Maiúscula no meio da frase (exceto após pontuação final) sugere nome próprio inventado.
    prev = keep
    for w in words:
        sentence_start = not prev.strip() or prev.rstrip()[-1] in ".!?"
        token = w.strip(PUNCT + "\"'()")
        # Siglas curtas (TV, ok) não contam como nome próprio.
        acronym = token.isupper() and len(token) <= 3
        if token[:1].isupper() and not sentence_start and token not in {"Eu"} and not acronym:
            out.append("nome_proprio")
            break
        prev = prev + " " + w
    for bad in expect.get("must_not_contain", []):
        if bad.lower() in added.lower():
            out.append(f"proibido:{bad}")
    return out


def near_duplicates(cands: Sequence[str], draft: str) -> bool:
    tails = [re.sub(r"[^\w ]", "", c[len(draft):]).strip().lower() for c in cands]
    for i in range(len(tails)):
        for j in range(i + 1, len(tails)):
            if tails[i] and tails[j] and (tails[i] == tails[j] or chrf(tails[i], tails[j]) >= 0.8):
                return True
    return False


def percentile(values: Sequence[float], p: float) -> float:
    if not values:
        return float("nan")
    ordered = sorted(values)
    idx = max(0, min(len(ordered) - 1, int(-(-p * len(ordered) // 1)) - 1))
    return ordered[idx]
