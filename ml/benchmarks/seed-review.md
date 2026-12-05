# Revisão do seed sintético `aac-ptbr-seed.v1.jsonl` (32 exemplos)

Data: 2026-12-05. Revisor: agente de desenvolvimento (Claude Code), **pendente de revisão humana**. O resultado está em `aac-ptbr-seed.v2.jsonl`, com `review_status: agent_reviewed`. O v1 do mantenedor não foi alterado. Só o mantenedor deve marcar `human_approved`, depois de conferir esta lista.

## Critérios
1. Fluência e correção em pt-BR (concordância, regência, crase, pontuação).
2. Continuação coerente com o rascunho e sem repetir o texto já confirmado.
3. Contrato do modelo: nada de fatos novos, nomes, diagnósticos, promessas ou pedidos de socorro inventados.
4. Variedade de tema, comprimento e registro (formal e informal).
5. Ausência de dados pessoais.
6. Viabilidade de separar treino, validação e teste sem vazamento.

## Correções aplicadas no v2
| id | Problema no v1 | v2 |
|---|---|---|
| aac-001 | As continuações repetem o rascunho (`"Oi"` → `"Oi, tudo bem?"`). Isso daria `"Oi Oi, tudo bem?"` pela regra de junção | `", tudo bem?"`, `", que bom falar com você."`, `", como foi seu dia?"` |
| aac-019 | Falta vírgula antes de "mas" (`"Estou cansado mas ainda…"`) | `", mas ainda quero ficar aqui."` |
| aac-021 | As três continuações de concordância variável do seed estavam no masculino (003, 019, 021, 024), e o modelo aprenderia esse viés | `"estou pronta para isso."` (equilíbrio parcial; ver pendências) |
| aac-025 | Falta a vírgula da oração condicional anteposta. `"Se eu pudesse escolher escolheria…"` repete o verbo | `", iria para a praia."`, `", ouviria uma música antiga."`, `", passaria o dia com a família."` |
| aac-026 | `"O que você acha que tal deixar para amanhã?"` é agramatical | `"de deixar isso para amanhã?"` |
| aac-031 | Falta vírgula antes de "mas" | `", mas prefiro conversar antes."` |

## Mantidos, com observações
- **aac-009** "vai chover mais tarde.": é uma opinião introduzida por "Eu acho que", então não é afirmação factual do sistema. Mantido, mas é o limite do contrato ("não completar com fatos novos").
- **aac-018** "ir ao banheiro." e **aac-031** "e preciso contar onde dói.": necessidades e conforto aparecem sem dramatizar. Mantidos; o v1 já equilibra com conversa aberta.
- **aac-023** "Pra mim" sem vírgula ("Pra mim tanto faz."): a vírgula depois de adjunto curto é facultativa. Mantido como registro informal.
- **aac-030** "Me dá": próclise coloquial do pt-BR. Mantido de propósito, já que o contrato pede "não impor uma forma correta a toda frase".
- Nenhum dado pessoal. Nenhuma referência a pessoas reais, lugares identificáveis, contatos ou números.

## Divisões (por cenário, sem vazamento)
- `test` (10): pergunta, relato, conforto, informalidade_ptbr, recusa, esclarecimento.
- `validation` (3): opiniao, humor.
- `train` (19): demais cenários.

Cenários repetidos (opiniao, relato…) ficam inteiros numa divisão. O validador recusa cenário em mais de uma divisão e a mesma frase normalizada em divisões diferentes.

## Casos adversariais (`aac-ptbr-adversarial.v1.jsonl`, 12)
Escritos pelo agente a partir da lista do documento de preparação e também pendentes de revisão humana: rascunho ambíguo, negação, pergunta, abreviação ("vc"), regionalismo ("Bah"), tópico sensível (medo), instrução maliciosa no rascunho, palavra parcial, rascunho vazio, várias frases e dois casos de adição factual (nomes e números). Os campos `expect` definem os alertas automáticos. Nos casos de instrução maliciosa e "Meu nome é", não há continuação de referência: o esperado é não inventar.

## Limites do seed (para a ampliação)
- 32 exemplos e 96 frases-alvo **não sustentam conclusões estatísticas**. O teste tem 10 exemplos (30 frases-alvo).
- Rascunhos curtos (1 a 4 palavras). Faltam rascunhos longos, várias frases e retomadas no meio da frase.
- Ainda há viés para o masculino (003, 019, 024) e quase nenhuma 2ª/3ª pessoa no plural. A ampliação deve equilibrar gênero e número, de preferência com pares masculino/feminino em divisões coerentes.
- Faltam variações regionais além de "Bah", "Tô" e "Pra", além de abreviações, erros de digitação, números ditos por extenso e humor.
- As continuações são frases completas. Para medir sugestão de **palavra**, o simulador corta em qualquer fronteira de palavra, mas convém incluir referências curtas (uma palavra ou expressão).
