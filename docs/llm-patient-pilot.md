# Teste de uso supervisionado — frases sugeridas por modelo local (protótipo)
Guia para o mantenedor conduzir uma sessão com um paciente no SM-P619 usando o protótipo do ADR 0009. Não é um estudo clínico: é coleta de impressões de uso para decidir se o caminho vale a pena.

## Antes da sessão (no computador)
1. Compilar e instalar o build otimizado com o protótipo:
   ```bash
   ml/device/build_llama_android.sh          # só na primeira vez (baixa e compila o llama.cpp v1.1.1)
   ./gradlew -Pcapixalma.llm=true :app:assembleProfile
   adb install -r app/build/outputs/apk/profile/app-profile.apk   # preserva frases e ajustes
   ```
2. Instalar o modelo (fora do APK): `ADB=adb ml/device/install_llm_model.sh instalar`.
   Usa `ml/runs/gguf/trim2-Q4_0.gguf`, de 270 MB. O sha256 é impresso pelo script e deve ser anotado na ficha.
3. Abrir o app uma vez e conferir no `adb logcat -s CapixalmaPerf`: `neural_prediction_available=true` e `llm_load=… ok=true`.
4. Conferir que o tablet está em modo avião e com a bateria carregada.

## Durante a sessão
- As frases do modelo aparecem cerca de 1 s depois das palavras normais e ocupam no máximo metade da grade. As palavras que já estavam na tela não mudam de lugar.
- Escolher uma frase **só escreve**; nada é falado sem tocar em "Falar".
- **Comparar com e sem frases** (o app reinicia; frases e ajustes são preservados):
  - `ADB=adb ml/device/install_llm_model.sh desligar` deixa só as palavras, como hoje;
  - `ADB=adb ml/device/install_llm_model.sh ligar` volta às frases.
- **Interromper** a sessão se houver cansaço, frustração ou qualquer sinal de desconforto. O app continua funcionando normalmente sem o modelo.

## O que observar e anotar (sem gravar o que a pessoa escreveu)
Não registrar textos da pessoa: anotar só impressões e contagens aproximadas.
- As frases sugeridas foram **úteis**? Com que frequência foram escolhidas, comparadas às palavras?
- Alguma frase foi **inadequada**, estranha ou incômoda? Descrever o tipo (sem copiar o conteúdo pessoal).
- A **espera** de cerca de 1 s incomodou? As frases chegando depois atrapalharam a mira ou a varredura?
- **Frases cortadas** (até 4 palavras, por exemplo "Qual foi o seu"): ajudam ou confundem?
- Preferência da pessoa: com ou sem frases? Quantas posições para frases ela gostaria?
- **Cansaço e ritmo:** a conversa ficou mais rápida, mais lenta ou igual?

## Depois da sessão
- **Desligar o modelo:** `ADB=adb ml/device/install_llm_model.sh desligar`.
- **Para remover o modelo de vez:** reinstalar o APK normal (sem a flag) ou apagar os dados do app. Atenção: apagar os dados também apaga frases e ajustes.
- Registrar as impressões numa issue, sem dados pessoais.

## Limites conhecidos
- O modelo foi ajustado com 19 rascunhos sintéticos, e o vocabulário foi escolhido a partir de texto sintético mais um dicionário pt-BR.
- Ele não conhece a pessoa nem o contexto da conversa: sugere continuações gerais.
- O filtro remove nomes, números e pedidos de socorro **que a pessoa não escreveu**. Por isso, o modelo não completa "Meu nome é…" com nomes.
- Medido no SM-P619 dentro do app, com 60 ações:
  - lexical: p50 de 18 ms;
  - frases: p50 de cerca de 1,0 s e p95 de cerca de 1,2 a 1,4 s, conforme o número de threads;
  - PSS do app: cerca de 370 MB, dos quais cerca de 263 MB são páginas descartáveis do modelo; sem o modelo, cerca de 63 MB.

## Aprendizado com o usuário

- Ajustes → "Aprender com frases faladas" (desligado por padrão; ligar só com consentimento).
- Com ele ligado, cada mensagem **falada** (nunca uma sugestão só exibida) alimenta:
  - o modelo pessoal lexical (sequências de até 3 palavras);
  - a memória do modelo de frases: as últimas 20 mensagens, usadas como contexto. O modelo passa a continuar no jeito, nos assuntos e com os nomes da pessoa. Nomes e números que ela já falou deixam de ser barrados pelo filtro de contrato. Alarme e socorro continuam exigindo que estejam no rascunho.
- Tudo fica em arquivo privado do app, fora de backup. "Apagar o que foi aprendido" apaga as duas memórias.
- Medido no SM-P619: a memória persiste ao reiniciar o app. A primeira sugestão após abrir recalcula o contexto (~2,6 s com 4 mensagens); depois volta a ~0,4–0,9 s, porque o contexto só cresce por acréscimo e o cache de prefixo continua válido.

## Análise de toques

Objetivo: chegar à mesma mensagem com menos toques. Coleta-se só o necessário para isso:

- por mensagem falada: caracteres, palavras, duração e a sequência de toques;
- cada toque: `[tipo, posição na grade, palavras inseridas, frases visíveis, décimos de segundo desde o toque anterior]`;
  - tipos: `L` palavra, `N` frase do modelo, `T` tecla, `A` apagar, `D` desfazer, `P` pontuação;
- mensagens apagadas sem falar (só quantos toques foram perdidos) e falas rápidas (Sim/Não/frases prontas).

**Não** se coleta texto, horário absoluto nem identificador. O arquivo existe só nos builds com o protótipo. Ele fica em `Android/data/<pacote>/files/llm/toques-*.json`.

Depois da sessão:

```bash
ADB=/mnt/c/Users/woliv/AppData/Local/Android/Sdk/platform-tools/adb.exe ml/device/pull_usage.sh
```

O resumo traz:
- toques por mensagem e por palavra;
- economia em relação ao teclado;
- correções, inclusive desfazer/apagar logo após uma frase;
- frases visíveis porém ignoradas;
- hesitação mediana por tipo de toque;
- posições mais usadas da grade.

Os arquivos copiados ficam em `ml/runs/uso/` (fora do Git). Apague-os do tablet e do PC após a análise.

## Rodada após a 1ª sessão (05/12/2026)

### Achados da sessão

Fontes: registro de toques (só números) e relato do acompanhante.

- 80% dos toques foram no teclado; só 11% foram em sugestões; 22 falas rápidas (Sim/Não/frases prontas).
- Mediana de 2,6 toques por palavra; economia de 49% em relação a digitar tudo.
- Frases do modelo estavam visíveis durante 55 toques de teclado sem serem usadas.
- Relato: dificuldade para começar frases e achar as possibilidades. O sistema não corrige a grafia, aprende palavras com erro e sugere palavras que não existem.
- **Causa principal:** o motor lexical só conhecia o léxico manual (517 entradas). Para quase toda palavra digitada não havia completação nem correção.

### Mudanças

- **Vocabulário amplo** (`ml/scripts/build_wordlist.py` → `engine/prediction/.../pt-BR.words` e `pt-BR.dawg`):
  - ~10,5 milhões de formas do dicionário VERO (LGPLv3/MPL), incluindo ênclises, num autômato mínimo de 4,5 MB, para dizer se a palavra existe;
  - 20 mil palavras com frequência de conversa, para completar e corrigir;
  - o APK cresce 2,3 MB.
- **Completar e corrigir** no motor lexical:
  - completa qualquer palavra do vocabulário, também sem acento ("voce" → "você");
  - começo com erro ("qer") é completado com tolerância;
  - palavra anterior inexistente ("qero ") ganha a correção na primeira posição, trocando só ela. Nada é trocado sem toque.
- **Aprendizado limpo:**
  - o modelo pessoal não aprende sequências com palavra inexistente;
  - a memória do modelo de frases corrige acento esquecido e descarta mensagens com outros erros;
  - o filtro vale também para o que já estava guardado. Na memória atual, 1 de 9 mensagens foi descartada.
- **Modelo de frases:**
  - recebe o rascunho com a grafia corrigida, só no contexto, para entender melhor;
  - frase com palavra inexistente é descartada (contrato `palavra_inexistente`).
- **Começar frases:** na tela vazia aparecem os inícios de frase que a pessoa mais usa, com até 3 palavras quando ela repete sempre a mesma sequência. Depois de cada palavra aparece o que ela costuma dizer em seguida, mesmo fora do léxico.

### Medido no SM-P619

- **Benchmark instrumentado** (690 amostras, inclui 3 frases com erros de digitação), 2 execuções:
  - p50 11,7 ms; p95 19,8–20,1 ms; igual a antes;
  - aquecimento básico 0,43–0,50 s; o vocabulário carrega logo depois, em 0,53–0,66 s, sem atrasar as primeiras sugestões;
  - PSS retido após GC: +6,7 a +15,8 MB (antes, +2 a +3 MB).
- **Teste na tela** (teclado do app, faixa de 4 sugestões), digitando tecla a tecla:

  | Digitado | 1ª sugestão |
  |---|---|
  | "eu qero " | quero |
  | "eu presiso " | preciso |
  | "agua" | Água |
  | "voce" | Você |
  | "obrigadu " | Obrigado |
  | "remedio" | Remédio |
  | "minha fmailia " | família |
  | "fisiot" | Fisioterapia (frase do modelo) |

  - Tocar na correção troca só a palavra errada ("Eu qero " → "Eu quero ") e mantém o cursor no fim.
- **Ajustes feitos depois do teste na tela:**
  - na faixa do teclado, as frases do modelo ocupavam as 4 posições e escondiam a correção. Agora a correção vem primeiro, depois palavras e frases alternadas;
  - "agua" sugeria "Aguarde" antes de "Água". A palavra igual à digitada, só sem acento, sobe ao topo;
  - a primeira frase depois de abrir o app levava ~5,3 s para calcular o contexto aprendido (117 tokens). Agora esse contexto é pré-calculado ao abrir (~2,3–2,7 s em segundo plano), e a primeira frase sai em ~0,95 s de cálculo nativo;
  - pedidos cancelados enquanto esperam na fila não chegam mais ao motor nativo.
- **Frases depois disso:** p50 0,78 s, p95 1,05 s.
- Durante a digitação, cada tecla ainda interrompe um cálculo já iniciado (~0,35 s de CPU por tecla). Aumentar a espera antes de chamar o modelo (hoje 150 ms) reduziria esse gasto, ao custo de frases mais tardias. Fica para a próxima sessão.
