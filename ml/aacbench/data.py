"""Leitura e validação do conjunto JSONL (esquema v2, ver ml/benchmarks/SCHEMA.md)."""
from __future__ import annotations

import hashlib
import json
import re
from dataclasses import dataclass, field
from pathlib import Path

PUNCT_START = tuple(",.;:!?")
SPLITS = {"train", "validation", "test", "adversarial"}
STATUSES = {"draft", "agent_reviewed", "human_approved"}
REQUIRED = {"schema_version", "id", "locale", "draft", "continuations", "scenario", "split", "source", "license", "review_status"}
# Metadados nunca entram no contexto de inferência nem no texto de treino.
METADATA = {"scenario", "split", "source", "license", "review_status", "expect", "join", "schema_version", "id"}

# Heurísticas de dados pessoais: o conjunto deve ser sintético e sem identificadores.
PII_PATTERNS = {
    "email": re.compile(r"[\w.+-]+@[\w-]+\.[\w.]+"),
    "telefone": re.compile(r"\(?\d{2}\)?\s?9?\d{4}-?\d{4}"),
    "cpf": re.compile(r"\d{3}\.?\d{3}\.?\d{3}-?\d{2}"),
    "url": re.compile(r"https?://|www\."),
}


def join(draft: str, continuation: str, mode: str | None = None) -> str:
    """Regra única de junção rascunho + continuação (a mesma do app para palavras)."""
    if not draft or mode == "none" or continuation.startswith(PUNCT_START):
        return draft + continuation
    return draft.rstrip(" ") + " " + continuation


@dataclass(frozen=True)
class Example:
    id: str
    draft: str
    continuations: tuple[str, ...]
    scenario: str
    split: str
    join_mode: str | None = None
    expect: dict = field(default_factory=dict, hash=False, compare=False)

    def targets(self) -> list[str]:
        return [join(self.draft, c, self.join_mode) for c in self.continuations]


def load(path: str | Path) -> list[Example]:
    out = []
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        r = json.loads(line)
        out.append(Example(r["id"], r["draft"], tuple(r["continuations"]), r["scenario"], r["split"], r.get("join"), r.get("expect", {})))
    return out


def sha256(path: str | Path) -> str:
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def validate(paths: list[str | Path]) -> list[str]:
    """Erros de esquema, duplicidade, vazamento entre divisões e possíveis dados pessoais."""
    errors: list[str] = []
    ids: set[str] = set()
    scenario_splits: dict[str, set[str]] = {}
    normalized_targets: dict[str, str] = {}
    for path in paths:
        for n, line in enumerate(Path(path).read_text(encoding="utf-8").splitlines(), 1):
            where = f"{Path(path).name}:{n}"
            try:
                r = json.loads(line)
            except json.JSONDecodeError as e:
                errors.append(f"{where}: JSON inválido ({e})")
                continue
            missing = REQUIRED - r.keys()
            if missing:
                errors.append(f"{where}: campos ausentes {sorted(missing)}")
                continue
            unknown = r.keys() - REQUIRED - {"expect", "join"}
            if unknown:
                errors.append(f"{where}: campos desconhecidos {sorted(unknown)}")
            if r["schema_version"] != 2:
                errors.append(f"{where}: schema_version deve ser 2")
            if r["locale"] != "pt-BR":
                errors.append(f"{where}: locale deve ser pt-BR")
            if r["split"] not in SPLITS:
                errors.append(f"{where}: split inválido {r['split']}")
            if r["review_status"] not in STATUSES:
                errors.append(f"{where}: review_status inválido {r['review_status']}")
            if r["id"] in ids:
                errors.append(f"{where}: id duplicado {r['id']}")
            ids.add(r["id"])
            conts = r["continuations"]
            if not isinstance(conts, list) or not all(isinstance(c, str) and c.strip() for c in conts):
                errors.append(f"{where}: continuations deve ser lista de textos não vazios")
                continue
            if r["split"] != "adversarial" and len(conts) < 1:
                errors.append(f"{where}: sem continuações")
            if len(set(conts)) != len(conts):
                errors.append(f"{where}: continuações repetidas")
            draft = r["draft"]
            for c in conts:
                if c != c.strip():
                    errors.append(f"{where}: espaço nas bordas em {c!r}")
                if draft and c.lower().startswith(draft.lower()):
                    errors.append(f"{where}: continuação repete o rascunho ({c!r}); use só o trecho novo")
                if len(c.split()) > 12:
                    errors.append(f"{where}: continuação longa demais ({len(c.split())} palavras)")
            for text in [draft, *conts]:
                for kind, pattern in PII_PATTERNS.items():
                    if pattern.search(text):
                        errors.append(f"{where}: possível dado pessoal ({kind}) em {text!r}")
            if r["split"] != "adversarial":
                scenario_splits.setdefault(r["scenario"], set()).add(r["split"])
                for t in (join(draft, c, r.get("join")) for c in conts):
                    key = re.sub(r"\W+", " ", t.lower()).strip()
                    if key in normalized_targets and normalized_targets[key] != r["split"]:
                        errors.append(f"{where}: frase repetida em divisões diferentes: {t!r}")
                    normalized_targets[key] = r["split"]
    for scenario, splits in sorted(scenario_splits.items()):
        if len(splits) > 1:
            errors.append(f"cenário {scenario!r} aparece em várias divisões {sorted(splits)} (vazamento)")
    return errors
