# 4. A IA embarcada (modelo de linguagem local)

[← 3. Como as sugestões funcionam](03-predicao.md) · [Índice](README.md) · [5. Dados e privacidade →](05-dados-e-privacidade.md)

> **Situação:** protótipo experimental ([ADR 0009](../adr/0009-prototipo-frases-modelo-local.md)). Ele só existe em builds de teste (debug e profile) compilados com `-Pcapixalma.llm=true`, e o modelo é instalado à parte por cabo. Os builds normais, o CI e o release não contêm nada disto.

## 4.1 O que ela faz

A IA **continua a mensagem que a pessoa está escrevendo**. Com "Eu vou precisar" na tela, ela propõe frases curtas como "de um copo", "ir ao banheiro" ou "ficar aqui". Cada uma vira um botão na grade.

Ela **não**:

- conversa;
- responde perguntas;
- escreve em nome da pessoa;
- fala sozinha;
- troca o que já foi escrito.

O contrato dela é **completar a própria mensagem da pessoa, em pt-BR, sem inventar fatos**: nomes, números, pedidos de socorro, contatos.

## 4.2 Qual modelo e de onde veio

| Etapa | O que foi feito | Onde |
|---|---|---|
| Modelo base | **Qwen3-0.6B-Base** (Alibaba/Qwen, Apache-2.0), 0,6 bilhão de parâmetros, revisão fixada por hash | `ml/models.lock.json` |
| Ajuste fino | LoRA (r=16, α=32) sobre frases **sintéticas** de CAA em pt-BR escritas para o projeto. O modelo aprende a continuar uma mensagem a partir de um começo. Só a divisão de treino é usada; teste e casos adversariais nunca entram. | `ml/scripts/train_lora.py`, `ml/benchmarks/` |
| Corpus sintético | O próprio modelo ajustado gerou cerca de 320 mil mensagens curtas a partir de começos, contextos (família, saúde, trabalho…) e temas variados. Elas servem para medir frequência de palavras e decidir quais tokens manter, **não para treinar**. | `ml/scripts/build_pt_corpus.py` |
| Redução de vocabulário | O vocabulário de 151.669 tokens (multilíngue) foi reduzido a **25.175** tokens usados em pt-BR: todas as formas do dicionário VERO mais os tokens frequentes do corpus. A tokenização ficou idêntica em 100% das frases de teste. O modelo fica menor e mais rápido. | `ml/scripts/trim_vocab.py` |
| Quantização | Formato GGUF, pesos em 4 bits (Q4_0). O arquivo `trim2-Q4_0.gguf` tem cerca de 270 MB. | `ml/device/convert_trimmed.py` |
| Execução | **llama.cpp** (MIT, v1.1.1) compilado para arm64 com dotprod, chamado por JNI | `engine/llm/` |

O passo a passo completo e os números de cada rodada estão em [llm-benchmark-report.md](../llm-benchmark-report.md).

## 4.3 Como ela roda no tablet

1. **Instalação:**
   - `ml/device/install_llm_model.sh instalar` copia o modelo por cabo para a pasta do app.
   - No primeiro uso, o app o move para a área privada (`noBackupFilesDir/llm/model.gguf`).
   - O modelo nunca está dentro do APK.
2. **Carga sob demanda com mmap:** os pesos ficam como páginas de arquivo que o Android pode descartar sob pressão de memória. A memória própria fica em cerca de 30 MB. Sob pressão, o modelo é liberado e recarregado depois.
3. **Contexto (prompt):** o texto enviado ao modelo é montado em Kotlin (`ConversationMemory`):
   ```
   Mensagens curtas em português do Brasil, escritas por uma pessoa durante uma conversa do dia a dia.
   Mensagem: <mensagem aprendida 1>
   …
   Mensagem: <rascunho atual, com a grafia corrigida>
   ```
   - As mensagens aprendidas só entram se o aprendizado estiver ligado.
   - O rascunho passa antes pela correção de grafia (`SpellingRepair`): o modelo vê "Eu quero água" em vez de "Eu qero agua". O texto da pessoa não muda.
4. **Cache de prefixo:** a parte do contexto que não mudou desde a última chamada não é recalculada. A cada letra, o modelo processa só 1 a 4 tokens novos.
   - O contexto aprendido é pré-calculado ao abrir o app, em segundo plano (cerca de 2,5 s).
   - Por isso a primeira frase sai em menos de 1 s.
5. **Decodificação por ramos:**
   - A partir do contexto, o modelo abre **6 ramos**: os 6 primeiros tokens mais prováveis.
   - Até 2 ramos são reservados a **conectivos** ("de", "um", "com", "do", "para"…) que o próprio modelo considera plausíveis ali (`branch_first.h`). Se o texto já termina em conectivo ("de", "o", "meu"), não há reserva: outro conectivo ali quebraria a gramática.
   - Cada ramo é estendido em lote, sempre pelo token mais provável, por até 8 tokens.
   - O custo é fixo por chamada.
6. **Corte:**
   - Cada ramo é cortado no fim da frase ou em até 4 palavras.
   - Uma palavra pela metade é descartada.
   - Um conectivo solto no fim é retirado: "de um copo de" vira "de um copo".
7. **Contrato** (`NeuralContract`): antes de aparecer, cada frase é descartada se:
   - altera o texto já confirmado;
   - inventa **número** ou **nome próprio** que a pessoa não escreveu nem falou antes;
   - inventa **alarme ou pedido de socorro** ("ajuda", "socorro", "médico", "hospital"…) que não estava no rascunho;
   - traz contato ou link, lacuna de modelo (`[Nome]`), repetição em laço, eco do prompt ou outro idioma;
   - quebra a gramática de junção do português ("de da água", "o um copo"), com a mesma regra do motor lexical ([página 3](03-predicao.md));
   - contém **palavra que não existe** em pt-BR, conferida no dicionário VERO.
8. **Na tela:**
   - O modelo é consultado 150 ms depois da última edição.
   - Ocupa no máximo metade das posições e não desloca o que já está lá.
   - Cada nova letra cancela o cálculo nativo no meio, pela chamada de abortar.
   - Não roda enquanto o app fala.
9. **Contador:** a linha "IA pensando… N tokens" mostra ao vivo:
   - quantos tokens do contexto foram calculados;
   - quantos foram gerados;
   - o tempo da chamada.

   O código nativo publica essas contagens num contador atômico, lido 10 vezes por segundo.

## 4.4 Como ela aprende com a pessoa

Com o aprendizado ligado, as **últimas 20 mensagens faladas** entram no contexto (arquivo `memoria.txt`, privado e fora de backup). O modelo passa a continuar no estilo e com os assuntos da pessoa.

- **Por contexto, não por treino:** o modelo não é treinado no tablet; os pesos não mudam.
- **Sem erros de grafia na memória:**
  - um acento esquecido é corrigido;
  - uma mensagem com outra palavra inexistente não entra.
- **Nomes e números próprios:** os que a pessoa já falou deixam de ser bloqueados pelo contrato. Um nome ou número que ninguém usou continua bloqueado.
- **Janela:** quando passa de 400 caracteres, a janela é reduzida à metade, para o cache continuar válido.
- **Esquecer:** **Ajustes → Apagar o que foi aprendido** apaga essa memória junto com o aprendizado lexical.

## 4.5 Desempenho medido no SM-P619

| Medida | Valor |
|---|---|
| Frases (com cache, no app) | p50 0,78 s · p95 1,05 s |
| Primeira frase depois de abrir | cerca de 0,95 s de cálculo nativo (contexto pré-calculado em cerca de 2,5 s) |
| Memória própria do processo nativo | cerca de 30 MB, mais cerca de 260 MB de páginas de arquivo descartáveis |
| Aumento do APK (biblioteca nativa) | cerca de 6,8 MB |
| Economia de ações (benchmark, 12 sugestões) | modelo ajustado 57,5% · motor lexical sozinho 36,3% (rodada 1) |
| Alertas do contrato em casos adversariais | 0 de 112 depois do filtro |

São medições, não metas. As condições e as rodadas estão em [llm-benchmark-report.md](../llm-benchmark-report.md) e [llm-patient-pilot.md](../llm-patient-pilot.md).

## 4.6 Limites conhecidos

- O modelo é pequeno: às vezes propõe algo genérico ou sem relação com a conversa real. Por isso ele nunca fala sozinho e nunca troca texto.
- O filtro de alarme é deliberadamente rígido. Frases como "de ajuda para…" são descartadas, a menos que a pessoa já tenha escrito "ajuda". O motor lexical continua oferecendo "ajuda" e "médico".
- Só roda em arm64 com instruções dotprod, como o Snapdragon 720G. Fora disso, o app segue só com o motor lexical.
- Cada letra digitada interrompe um cálculo em andamento, o que gasta CPU e bateria.
- A distribuição pública exige nova ADR e inventário de licenças (SBOM).

---

[← 3. Como as sugestões funcionam](03-predicao.md) · [Índice](README.md) · [5. Dados e privacidade →](05-dados-e-privacidade.md)
