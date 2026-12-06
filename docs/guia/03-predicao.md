# 3. Como as sugestões funcionam

[← 2. Usando o aplicativo](02-uso-do-app.md) · [Índice](README.md) · [4. A IA embarcada →](04-ia-embarcada.md)

As sugestões vêm de duas fontes, nesta ordem:

1. O **motor lexical** é determinístico, offline e está sempre presente. Responde em cerca de 10 ms no tablet de referência.
2. O **modelo de linguagem local** é opcional. É o protótipo de IA da [página 4](04-ia-embarcada.md) e chega cerca de 1 s depois, sem tirar do lugar o que já está na tela.

Nenhuma sugestão é falada sozinha: tocar numa sugestão só acrescenta texto ao rascunho. A fala acontece apenas quando a pessoa toca em **Falar**.

O código está em `engine/prediction`. As decisões estão em [ADR 0008](../adr/0008-comunicacao-preditiva.md) e o relatório de medições em [predictive-communication-report.md](../predictive-communication-report.md).

## 3.1 Pedido de sugestões

A cada edição, o `CommunicationViewModel` envia ao motor um retrato do rascunho (`PredictionRequest`). Ele contém:

- o texto e a posição do cursor;
- a revisão (um número que muda a cada edição);
- quantas posições há na grade;
- o contexto autorizado: gênero de quem fala, maiúscula automática e se o aprendizado pessoal está ligado.

Uma edição nova cancela o pedido anterior. Uma resposta de uma revisão antiga é descartada. Se o motor falhar ou passar de 400 ms, entra uma lista estática de contingência (`CompositePredictionEngine`). A comunicação básica nunca depende de a predição funcionar.

## 3.2 O motor lexical (`RulePredictionEngine`)

### Recursos que ele lê

| Recurso | O que é | Onde |
|---|---|---|
| Léxico autoral | 492 entradas escritas à mão (das quais saem as conjugações): pronomes, verbos com conjugação e complementos ("precisar" pede infinitivo, "de" ou objeto), substantivos com gênero, número e classe de sentido (bebida, comida, pessoa…), artigos, preposições, contrações e expressões prontas. | `pt-BR.lex` |
| Corpus-semente | Frases curtas de conversa escritas para o projeto; delas saem trigramas (sequências de três palavras). | `pt-BR.seed` |
| Vocabulário amplo | 20.065 palavras com frequência em conversa, contadas em corpora sintéticos e filtradas pelo dicionário. | `pt-BR.words` |
| Autômato do dicionário | 10,5 milhões de formas do dicionário pt-BR VERO num autômato mínimo (DAWG) de 4,5 MB. Diz se uma palavra existe. | `pt-BR.dawg` |
| Aprendizado pessoal | Sequências de palavras que a pessoa falou (opcional, ver 3.5). | banco local (Room) |

Os recursos ficam em `engine/prediction/src/main/resources/br/com/capixalma/engine/prediction/`.

### Análise da frase

`Grammar.analyze` lê a frase inteira, não só a última palavra. Ela identifica:

- o **sujeito** e sua pessoa ("eu" → 1ª do singular);
- a **concordância nominal** esperada ("uma" → feminino singular);
- se é **pergunta**;
- o que a última palavra **pede a seguir**, como peso por lugar sintático.

Exemplos:

- depois de "precisar": infinitivo (1,0), substantivo (0,85), "de" (0,9);
- depois de um artigo: substantivo;
- depois de "em": contração ("na", "no").

O resultado também guarda a **preferência de sentido** do verbo. "Beber" prefere bebidas, então "água" e "café" sobem, sem esconder o resto.

### Montagem e ordenação dos candidatos

1. **Gramática:** toda palavra do léxico que cabe num lugar esperado recebe o peso do lugar, multiplicado pela concordância. Com "Ele" + verbo, "estou" vale 0 e "está" vale 1.
2. **Contração:** depois de "em", "de", "por" ou "a", é oferecida a forma fundida ("em" + "a" → "na"), que substitui a preposição.
3. **Estatística:** trigramas do corpus e do uso pessoal somam pontos (`0,9·√p` e `1,1·√p`). Também podem trazer palavras que a gramática não previu.
4. **Vocabulário amplo:** com letras digitadas, completa a palavra a partir das 20 mil palavras (ver 3.3).
5. **Correção:** se a palavra anterior não existe, a correção vai para o primeiro lugar (ver 3.4).
6. **Continuações pessoais:** palavras e frases que a pessoa costuma dizer naquele ponto (ver 3.5).
7. **Variedade:**
   - no máximo duas formas por lema ("quero", "queria");
   - uma palavra solta não repete o começo de uma expressão já mostrada;
   - uma mesma classe ocupa no máximo cerca de 60% das posições.
8. **Conectivos garantidos:** até três conectivos que a gramática espera ganham lugar entre os primeiros, no máximo dois da mesma classe. Exemplos: "de", "um", "do", "com", "meu". Sem isso, "água" e "comida" escondiam o "de" depois de "Eu vou precisar".
9. **Gramática de junção** (`Junction.kt`): uma regra única para as palavras de ligação do português, usada pelo motor e pelo filtro da IA:
   - depois de preposição não vem outra preposição nem contração ("de da", "de para");
   - "de", "em", "por" e "a" com artigo definido ou demonstrativo precisam contrair ("de o" → "do", "em esse" → "nesse");
   - depois de artigo ou contração vem nome, adjetivo ou possessivo ("o meu", "da minha"), nunca "o um" ou "do de";
   - nenhuma sugestão quebra essas regras.
10. **Linha de conectivos** (ligada por padrão, só no modo Sugestões):
   - a primeira linha da grade é só de conectivos: preposições, artigos, contrações e possessivos;
   - em geral, primeiro entram os que a gramática e a estatística esperam ali, com concordância ("uma" depois de "comer"), e depois os mais comuns;
   - depois de "de", "em" ou "por": ordem fixa "um, uma, uns, umas, meu, minha…". As contrações ("da", "do") ficam fora da linha, porque ao lado do "de" já escrito pareciam "de da";
   - depois de "com", "para", "sem"…: "o, a, um, uma, meu, minha…";
   - depois de artigo, contração, possessivo ou demonstrativo ("um", "do", "minha"), a linha **some** e o espaço volta para as palavras, porque ali vem o nome;
   - no começo da frase, artigos e possessivos;
   - esses conectivos não se repetem no resto da grade (`connectorSlots` em `PredictionContext`).
11. **Pontuação:** `.`, `?`, `!` e `,` ficam numa linha fixa. A mais provável é destacada: "?" depois de "Você quer…".

Candidatos fracos demais são descartados: uma posição vazia é melhor que uma sugestão sem sentido.

### Grade fixa

A grade tem 6, 9, 12 ou 16 posições, conforme os ajustes. Uma sugestão que continua válida **não muda de lugar** quando a lista é recalculada (`SuggestionSlots`). As posições livres recebem as novas na ordem do ranking. Isso evita que a pessoa erre o toque porque o alvo andou. O modo Teclado mostra uma faixa com as 4 melhores.

## 3.3 Busca no vocabulário: completar o que está sendo digitado

Com um começo de palavra digitado (`Vocabulary.complete`):

- **Sem acento:** a busca ignora acentos e maiúsculas, então "voce" encontra "você" e "agua" encontra "água". A busca é binária sobre a lista em ordem alfabética sem acento.
- **Com acento:** se o começo já tem acento, só entram formas com o mesmo começo acentuado.
- **Ordem:** os resultados seguem a frequência em conversa, mais o uso pessoal.
- **Só faltou o acento:** se o digitado é igual a uma palavra, faltando só o acento ("agua" → "água"), ela ganha um bônus e vai para o topo.
- **Começo com erro** (`fuzzyComplete`): se nenhuma palavra começa assim, a busca tolera erro. Com "qer", aparecem "quero" e "querer".

## 3.4 Correção de grafia

Quando a palavra anterior ao cursor está completa e **não existe** (não está no autômato do dicionário nem na lista):

- `Vocabulary.corrections` procura palavras a até 1 letra de distância (palavras de até 4 letras) ou 2 letras (as demais).
  - A distância é de Damerau-Levenshtein: letra trocada, faltando, sobrando ou invertida.
  - A primeira letra precisa coincidir, ou a segunda, se a primeira saiu errada.
  - A ordem é frequência menos 0,35 por letra de diferença.
- As até 2 melhores correções entram em **primeiro lugar** na grade e na faixa do teclado.
- Tocar na correção troca **só a palavra errada**: "Eu qero " vira "Eu quero ".
- Uma palavra com maiúscula no meio da frase é tratada como **nome próprio** e não é corrigida.

Exemplos medidos no tablet: qero → quero, presiso → preciso, obrigadu → Obrigado, fmailia → família, remedio → Remédio.

O mesmo vocabulário corrige o texto **antes** de ele chegar ao modelo de IA ("Eu qero agua" vira "Eu quero água" só no contexto enviado ao modelo). O rascunho da pessoa nunca é alterado sem um toque dela.

## 3.5 Aprendizado pessoal (opcional)

Desligado por padrão. Liga-se em **Ajustes → Aprendizado pessoal**.

- **O que aprende:** só as mensagens que a pessoa **falou**, nunca rascunhos apagados nem sugestões apenas mostradas. Delas saem sequências de até três palavras com contagem (`PersonalModel`), guardadas no banco local (`LearnedSequence`).
- **Erro não entra:** uma sequência com palavra inexistente é descartada, então erro de digitação não vira sugestão.
- **Como aparece:** as sequências somam pontos às palavras que a pessoa costuma usar. Quando um caminho se repete (≥ 60% das vezes e pelo menos 2 vezes), as palavras são encadeadas como frase: "Domingo eu vou" → "ao jogo do Flamengo".
- **Começo de frase:** as aberturas que a pessoa mais usa ganham um pequeno bônus.
- **Esquecer:** **Ajustes → Esquecer** apaga tudo, inclusive a memória do modelo de IA.

## 3.6 Como a IA entra na grade

Quando o modelo local existe (ver [página 4](04-ia-embarcada.md)):

1. As sugestões lexicais aparecem primeiro.
2. Depois de 150 ms sem nova edição, o modelo é consultado.
3. Suas frases ocupam **no máximo metade** das posições fora da linha de conectivos. Essas posições ficam reservadas, com um robozinho animado, enquanto a IA calcula.
4. A ordem fica assim:
   - correção de grafia primeiro;
   - depois palavras e frases alternadas;
   - por fim a pontuação.
5. Uma frase do modelo que repete uma palavra solta já mostrada é descartada.
6. Cada nova letra cancela o cálculo do modelo.
7. Enquanto o app fala, o modelo não é consultado.

---

[← 2. Usando o aplicativo](02-uso-do-app.md) · [Índice](README.md) · [4. A IA embarcada →](04-ia-embarcada.md)
