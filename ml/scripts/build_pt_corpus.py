"""
Gera um corpus SINTÉTICO de mensagens curtas em pt-BR com o próprio modelo (amostragem com semente
fixa), para escolher o vocabulário reduzido. Sem dados pessoais e sem rede. A divisão de teste não
entra: os inícios vêm de uma lista genérica e das divisões train/validation.

Uso: ml/.venv/bin/python ml/scripts/build_pt_corpus.py --model ml/runs/lora-merged --out ml/runs/vocab/corpus.txt
"""
from __future__ import annotations

import argparse
import os
import sys
from pathlib import Path

os.environ.setdefault("HF_HUB_OFFLINE", "1")
os.environ.setdefault("HF_HUB_DISABLE_TELEMETRY", "1")
os.environ.setdefault("USE_HUB_KERNELS", "NO")
ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from aacbench.data import load  # noqa: E402
from aacbench.engines import PREFIX  # noqa: E402

STARTERS = """Eu|Você|A gente|Hoje|Amanhã|Ontem|Agora|Quero|Queria|Preciso|Não|Sim|Obrigado|Obrigada|Por favor|Onde|Quando|Como|Por que|O que|Quem|Qual|Meu|Minha|Estou|Tô|Vamos|Pode|Posso|Me|Te|Tudo|Bom dia|Boa tarde|Boa noite|Oi|Olá|Tchau|Desculpa|Gostei|Adorei|Achei|Acho|Sinto|Tenho|Estava|Fui|Vou|Ela|Ele|Eles|Elas|Nós|Minha mãe|Meu pai|Na escola|No trabalho|Em casa|Depois|Antes|Mais|Menos|Muito|Pouco|Está|Faz|Fazer|Comer|Beber|Dormir|Sair|Ficar|Ligar|Ver|Ouvir|Falar|Ajuda|Dor|Frio|Calor|Fome|Sede|Cansado|Cansada|Feliz|Triste|Bravo|Brava|Nervoso|Nervosa|Calma|Espera|Já|Ainda|Talvez|Claro|Beleza|Valeu|Que legal|Nossa|Caramba|Poxa|Sério|Exatamente|Também|Só|Então|Mas|Porque|Se|Quanto|Quantos""".split("|")


# Contextos de conversa do público-alvo (amigos, família, trabalho e necessidades do dia a dia).
CONTEXTS = [
    "trocadas entre amigos, com gírias e linguagem informal",
    "trocadas entre pessoas da mesma família, em casa",
    "trocadas entre colegas de trabalho, num tom profissional e educado",
    "trocadas entre colegas de escola ou faculdade",
    "sobre saúde, consultas, remédios, dores e cuidados pessoais",
    "sobre comida, compras, casa, transporte e tarefas do dia a dia",
    "sobre sentimentos, opiniões, planos e lembranças",
    "sobre lazer, esportes, música, novelas, séries, jogos e viagens",
    "com datas, horários, dias da semana, meses e números escritos por extenso",
    "trocadas por mensagem de celular, curtas e diretas",
]
# Temas amplos: a pessoa precisa conseguir falar sobre qualquer assunto.
TOPICS = [
    "sobre política, eleições, governo, leis e direitos", "sobre religião, fé, espiritualidade e filosofia",
    "sobre ciência, natureza, animais, plantas e o universo", "sobre tecnologia, celular, internet, computador e aplicativos",
    "sobre dinheiro, contas, salário, banco, compras e preços", "sobre corpo, sexualidade, relacionamentos e namoro",
    "sobre notícias, acontecimentos, cidade, bairro e segurança", "sobre arte, cinema, livros, música, dança e cultura",
    "sobre culinária, receitas, restaurantes e bebidas", "sobre futebol, vôlei, natação, academia e esportes paralímpicos",
    "sobre acessibilidade, deficiência, cadeira de rodas, terapias e inclusão", "sobre escola, provas, matemática, história e geografia",
    "sobre emprego, carreira, entrevista, chefe e salário", "sobre viagens, praia, campo, avião, ônibus e hotel",
    "sobre clima, chuva, calor, frio e estações do ano", "sobre roupas, moda, cabelo, maquiagem e aparência",
    "sobre casa, móveis, limpeza, reforma e vizinhos", "sobre crianças, bebês, gravidez, escola e brincadeiras",
    "sobre idosos, aposentadoria, memória e cuidados", "sobre animais de estimação, cachorro, gato e veterinário",
    "sobre emoções difíceis, raiva, medo, tristeza, ansiedade e solidão", "sobre alegria, humor, piadas, festas e comemorações",
    "sobre hospital, exames, cirurgia, sintomas e tratamentos", "sobre direitos, documentos, cartório, INSS e benefícios",
    "sobre jogos, videogame, redes sociais, vídeos e streaming", "sobre história do Brasil, cultura popular, festas juninas e carnaval",
    "sobre trânsito, carro, moto, bicicleta e transporte público", "sobre meio ambiente, reciclagem, poluição e sustentabilidade",
    "com reclamações, pedidos de desculpa, elogios e agradecimentos", "com perguntas sobre o que a outra pessoa pensa e sente",
]
MORE_STARTERS = """Bora|Partiu|E aí|Cara|Mano|Amiga|Amigo|Gente|Mãe|Pai|Vó|Vô|Filho|Filha|Tia|Tio|Pessoal|Chefe|Bom trabalho|Reunião|Relatório|Projeto|Cliente|Prazo|Consulta|Remédio|Médico|Enfermeira|Fisioterapia|Fono|Escola|Aula|Prova|Trabalho|Férias|Fim de semana|Sábado|Domingo|Segunda|Às|Daqui a pouco|Mais tarde|Semana que vem|Parabéns|Feliz|Saudade|Te amo|Estou com|Tô com|Me ajuda|Me passa|Me avisa|Pode|Vou|Vamos|Quer|Sabe|Lembra|Viu|Olha|Escuta|Espera|Calma|Desculpa|Licença|Com licença|Tudo bem|Beleza|Combinado|Fechado|Certo|Ok|Não sei|Não posso|Não consigo|Consigo|Gosto|Não gosto|Prefiro|Odeio|Amo""".split("|")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", default=str(ROOT / "runs/lora-merged"))
    ap.add_argument("--out", default=str(ROOT / "runs/vocab/corpus.txt"))
    ap.add_argument("--samples", type=int, default=24000)
    ap.add_argument("--batch", type=int, default=384)
    ap.add_argument("--max-new-tokens", type=int, default=28)
    ap.add_argument("--seed", type=int, default=42)
    ap.add_argument("--contexts", action="store_true", help="varia o contexto de conversa no prompt")
    ap.add_argument("--topics", action="store_true", help="usa os temas amplos (TOPICS) em vez dos contextos")
    args = ap.parse_args()

    import torch
    from transformers import AutoModelForCausalLM, AutoTokenizer

    torch.manual_seed(args.seed)
    tok = AutoTokenizer.from_pretrained(args.model, local_files_only=True)
    tok.padding_side = "left"
    model = AutoModelForCausalLM.from_pretrained(args.model, dtype=torch.bfloat16, local_files_only=True).to("cuda").eval()
    seeds = [""] + STARTERS + (MORE_STARTERS if (args.contexts or args.topics) else []) + [e.draft.rstrip() for e in load(ROOT / "benchmarks/aac-ptbr-seed.v2.jsonl") if e.split != "test"]
    Path(args.out).parent.mkdir(parents=True, exist_ok=True)
    n = 0
    with open(args.out, "w", encoding="utf-8") as out:
        while n < args.samples:
            starts = [seeds[(n + i) % len(seeds)] for i in range(args.batch)]
            if args.contexts or args.topics:
                pool = TOPICS if args.topics else CONTEXTS
                heads = [f"Mensagens curtas em português do Brasil, {pool[((n + i) // len(seeds)) % len(pool)]}.\nMensagem: "
                         for i in range(args.batch)]
            else:
                heads = [PREFIX] * args.batch
            enc = tok([h + s for h, s in zip(heads, starts)], return_tensors="pt", padding=True).to("cuda")
            with torch.inference_mode():
                gen = model.generate(**enc, do_sample=True, temperature=1.0, top_p=0.95,
                                     max_new_tokens=args.max_new_tokens, pad_token_id=tok.eos_token_id)
            texts = tok.batch_decode(gen[:, enc["input_ids"].shape[1]:], skip_special_tokens=True)
            for s, t in zip(starts, texts):
                line = (s + t).split("\n")[0].strip()
                if line:
                    out.write(line + "\n")
            n += args.batch
            print(f"{n}/{args.samples}", end="\r", flush=True)
    print(f"\ncorpus: {args.out}")


if __name__ == "__main__":
    main()
