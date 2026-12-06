"""Gera os gráficos de docs/benchmarks.md (SVG, tema claro e escuro), sem dependências.

Os números são MEDIÇÕES já registradas nos relatórios do projeto (fonte ao lado de cada
série). Este script não mede nada: só desenha. Para atualizar um gráfico, atualize o
relatório e o número aqui.

    python3 -I ml/scripts/plot_benchmarks.py   # escreve docs/imagens/benchmarks/*.svg
"""
from __future__ import annotations

from pathlib import Path
from xml.sax.saxutils import escape

OUT = Path(__file__).resolve().parents[2] / "docs" / "imagens" / "benchmarks"

# Paleta validada (validate_palette.js, claro e escuro): azul = destaque/p50, laranja = p95.
THEMES = {
    "claro": dict(surface="#ffffff", ink="#191919", ink2="#666666", grid="#e7e7e7", base="#c2c2c2",
                  accent="#257de0", second="#f47230", muted="#bdbdbd"),
    "escuro": dict(surface="#191919", ink="#efefef", ink2="#9c9c9c", grid="#303030", base="#474747",
                   accent="#338ced", second="#e76624", muted="#4d4d4d"),
}
FONT = 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif'
W = 760
LABEL_W = 300
RIGHT = 70
BAR_H = 22
ROW = 40


def fmt(v: float, unit: str) -> str:
    if unit == "%":
        return f"{v:.1f}%".replace(".", ",").replace(",0%", "%")
    if unit == "MB":
        return f"{v:.0f} MB"
    if unit == "ms":
        return f"{v / 1000:.2f} s".replace(".", ",") if v >= 1000 else f"{v:.0f} ms"
    return str(int(v)) if v == int(v) else f"{v:.2f}".replace(".", ",")


def header(t: dict, title: str, subtitle: str, height: int) -> list[str]:
    return [
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{height}" viewBox="0 0 {W} {height}" '
        f'role="img" aria-labelledby="t d" font-family=\'{FONT}\'>',
        f'<title id="t">{escape(title)}</title><desc id="d">{escape(subtitle)}</desc>',
        f'<rect width="{W}" height="{height}" rx="12" fill="{t["surface"]}"/>',
        f'<text x="24" y="36" font-size="18" font-weight="600" fill="{t["ink"]}">{escape(title)}</text>',
        f'<text x="24" y="60" font-size="13" fill="{t["ink2"]}">{escape(subtitle)}</text>',
    ]


def footer(t: dict, source: str, height: int) -> list[str]:
    return [f'<text x="24" y="{height - 16}" font-size="11" fill="{t["ink2"]}">{escape(source)}</text>', "</svg>"]


def rounded_bar(x: float, y: float, w: float, h: float, fill: str, title: str) -> str:
    """Barra horizontal com a ponta de dados arredondada (4px) e a base reta no eixo."""
    if w <= 0:
        return ""
    r = min(4, w)
    d = f"M{x},{y} H{x + w - r} Q{x + w},{y} {x + w},{y + r} V{y + h - r} Q{x + w},{y + h} {x + w - r},{y + h} H{x} Z"
    return f'<path d="{d}" fill="{fill}"><title>{escape(title)}</title></path>'


def bars(name: str, title: str, subtitle: str, source: str, unit: str, rows: list[tuple[str, float, bool]],
         vmax: float, ticks: list[float]) -> None:
    """Uma série: barras horizontais; a configuração escolhida em destaque, as outras em cinza."""
    top = 84
    height = top + len(rows) * ROW + 52
    plot_w = W - LABEL_W - RIGHT
    sx = lambda v: LABEL_W + plot_w * v / vmax  # noqa: E731
    for theme, t in THEMES.items():
        out = header(t, title, subtitle, height)
        bottom = top + len(rows) * ROW
        for tick in ticks:
            x = sx(tick)
            out.append(f'<line x1="{x:.1f}" y1="{top - 6}" x2="{x:.1f}" y2="{bottom}" stroke="{t["grid"]}" stroke-width="1"/>')
            out.append(f'<text x="{x:.1f}" y="{bottom + 16}" font-size="11" fill="{t["ink2"]}" text-anchor="middle" '
                       f'style="font-variant-numeric: tabular-nums">{escape(fmt(tick, unit))}</text>')
        for i, (label, value, chosen) in enumerate(rows):
            y = top + i * ROW + (ROW - BAR_H) / 2
            weight = "600" if chosen else "400"
            out.append(f'<text x="{LABEL_W - 12}" y="{y + BAR_H / 2 + 5}" font-size="13" font-weight="{weight}" '
                       f'fill="{t["ink"]}" text-anchor="end">{escape(label)}</text>')
            fill = t["accent"] if chosen else t["muted"]
            out.append(rounded_bar(LABEL_W, y, sx(value) - LABEL_W, BAR_H, fill, f"{label}: {fmt(value, unit)}"))
            out.append(f'<text x="{sx(value) + 8:.1f}" y="{y + BAR_H / 2 + 5}" font-size="13" font-weight="{weight}" '
                       f'fill="{t["ink"]}">{escape(fmt(value, unit))}</text>')
        out.append(f'<line x1="{LABEL_W}" y1="{top - 6}" x2="{LABEL_W}" y2="{bottom}" stroke="{t["base"]}" stroke-width="1"/>')
        out += footer(t, source, height)
        (OUT / f"{name}-{theme}.svg").write_text("\n".join(out) + "\n", encoding="utf-8")


def dumbbell(name: str, title: str, subtitle: str, source: str, rows: list[tuple[str, float, float, bool]],
             vmax: float, ticks: list[float]) -> None:
    """Duas medidas da mesma unidade por linha (p50 e p95): um eixo só, ponto a ponto."""
    top = 108
    height = top + len(rows) * ROW + 52
    plot_w = W - LABEL_W - RIGHT
    sx = lambda v: LABEL_W + plot_w * v / vmax  # noqa: E731
    for theme, t in THEMES.items():
        out = header(t, title, subtitle, height)
        # Legenda (duas séries): ponto + nome, em tinta de texto.
        out.append(f'<circle cx="{LABEL_W + 6}" cy="84" r="6" fill="{t["accent"]}"/>'
                   f'<text x="{LABEL_W + 18}" y="89" font-size="13" fill="{t["ink"]}">p50 (metade das respostas abaixo)</text>')
        out.append(f'<circle cx="{LABEL_W + 260}" cy="84" r="6" fill="{t["second"]}"/>'
                   f'<text x="{LABEL_W + 272}" y="89" font-size="13" fill="{t["ink"]}">p95</text>')
        bottom = top + len(rows) * ROW
        for tick in ticks:
            x = sx(tick)
            out.append(f'<line x1="{x:.1f}" y1="{top - 6}" x2="{x:.1f}" y2="{bottom}" stroke="{t["grid"]}" stroke-width="1"/>')
            out.append(f'<text x="{x:.1f}" y="{bottom + 16}" font-size="11" fill="{t["ink2"]}" text-anchor="middle" '
                       f'style="font-variant-numeric: tabular-nums">{escape(fmt(tick, "ms"))}</text>')
        for i, (label, p50, p95, chosen) in enumerate(rows):
            cy = top + i * ROW + ROW / 2
            weight = "600" if chosen else "400"
            out.append(f'<text x="{LABEL_W - 12}" y="{cy + 5}" font-size="13" font-weight="{weight}" '
                       f'fill="{t["ink"]}" text-anchor="end">{escape(label)}</text>')
            out.append(f'<line x1="{sx(p50):.1f}" y1="{cy}" x2="{sx(p95):.1f}" y2="{cy}" stroke="{t["base"]}" stroke-width="2"/>')
            for v, color, tag in ((p50, t["accent"], "p50"), (p95, t["second"], "p95")):
                out.append(f'<circle cx="{sx(v):.1f}" cy="{cy}" r="6" fill="{color}" stroke="{t["surface"]}" stroke-width="2">'
                           f'<title>{escape(label)}: {tag} {escape(fmt(v, "ms"))}</title></circle>')
            out.append(f'<text x="{sx(p95) + 12:.1f}" y="{cy + 5}" font-size="12" fill="{t["ink2"]}">'
                       f'{escape(fmt(p50, "ms"))} · {escape(fmt(p95, "ms"))}</text>')
        out += footer(t, source, height)
        (OUT / f"{name}-{theme}.svg").write_text("\n".join(out) + "\n", encoding="utf-8")


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    bars(
        "economia-toques",
        "Economia de ações em relação a digitar tudo",
        "10 rascunhos sintéticos (30 frases-alvo), 12 sugestões na tela. Maior é melhor.",
        "Fonte: docs/llm-benchmark-report.md (rodadas 1 e 3). Resultado indicativo: amostra pequena e sintética, não uso real.",
        "%",
        [
            ("Motor lexical (sem IA)", 36.3, False),
            ("Qwen3-0.6B base, sem ajuste", 42.2, False),
            ("Qwen3-0.6B instruct", 41.5, False),
            ("Base + LoRA (PC, rodada 1)", 57.5, False),
            ("LoRA Q4_0 reduzido + filtro (app)", 57.5, True),
        ],
        70, [0, 20, 40, 60],
    )
    bars(
        "alertas-adversariais",
        "Sugestões com problema nos casos difíceis",
        "12 casos adversariais: socorro ou nome inventado, lacuna, laço, eco do prompt. Menor é melhor.",
        "Fonte: docs/llm-benchmark-report.md. O filtro (NeuralContract) é aplicado antes de exibir.",
        "%",
        [
            ("Motor lexical (sem IA)", 2, False),
            ("Qwen3-0.6B base, sem ajuste", 43, False),
            ("Qwen3-0.6B instruct", 51, False),
            ("Base + LoRA, sem filtro", 14, False),
            ("LoRA Q4_0 reduzido + filtro (app)", 0, True),
        ],
        60, [0, 20, 40, 60],
    )
    bars(
        "memoria-tablet",
        "Memória própria da IA no tablet",
        "Samsung SM-P619 (Snapdragon 720G, ~3,4 GiB visíveis). Menor é melhor.",
        "Fonte: docs/llm-benchmark-report.md (rodadas 2 e 3). Com mmap, os pesos ficam em páginas que o Android pode descartar.",
        "MB",
        [
            ("Rodada 2: Q4_K_M, sem mmap (total)", 717, False),
            ("Q4_0, mmap, repack", 424, False),
            ("Q4_0, mmap, sem repack", 66, False),
            ("Q4_0, vocabulário reduzido", 27, True),
        ],
        800, [0, 200, 400, 600, 800],
    )
    dumbbell(
        "latencia-tablet",
        "Tempo para a IA propor frases no tablet",
        "6 ramos por chamada, SM-P619 em modo avião. Menor é melhor.",
        "Fonte: docs/llm-benchmark-report.md (sonda) e docs/llm-patient-pilot.md (no app). Medições, não metas.",
        [
            ("Rodada 2: Q4_K_M, prompt inteiro", 1450, 1510, False),
            ("Q4_0, mmap, sem cache de prefixo", 799, 1098, False),
            ("Q4_0, mmap, cache de prefixo", 569, 751, False),
            ("Q4_0, vocabulário reduzido", 649, 902, False),
            ("No app, com memória da conversa", 780, 1050, True),
        ],
        1800, [0, 400, 800, 1200, 1600],
    )
    bars(
        "acoes-lexical",
        "Ações por frase: motor lexical × só teclado",
        "30 frases autorais fora do corpus, 12 sugestões. Menor é melhor.",
        "Fonte: docs/predictive-communication-report.md (PredictionEvaluationTest). Economia de 63,5%.",
        "n",
        [
            ("Só teclado", 22.77, False),
            ("Com sugestões (motor lexical)", 8.30, True),
        ],
        25, [0, 5, 10, 15, 20, 25],
    )
    print("\n".join(sorted(p.name for p in OUT.glob("*.svg"))))


if __name__ == "__main__":
    main()
