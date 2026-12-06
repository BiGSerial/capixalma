# Capixalma

**A liberdade de continuar sendo.**

Aplicativo Android livre (GPL-3.0) e gratuito de **comunicação aumentativa e alternativa (CAA)** para pessoas que perderam ou estão perdendo a fala por condições neurodegenerativas. A pessoa monta a mensagem tocando em sugestões ou no teclado, e o tablet fala por ela. Identidade brasileira, alma capixaba e propósito universal.

## O produto

- **Escrever com poucos toques.** Uma grade fixa de sugestões entende a frase: completa palavras, mesmo sem acento ("agua" vira "água"); corrige erros ("qero" vira "quero"); propõe a próxima palavra com concordância e conectivos ("Eu vou precisar" → "de", "água"…).
- **Falar com voz offline.** Voz do sistema ou voz neural Piper que roda no próprio tablet.
- **Frases prontas e favoritas**, **Sim/Não** de um toque, **Ampliar** para mostrar o texto grande, **Chamar atenção** com som.
- **IA embarcada (experimental).** Um modelo de linguagem pequeno, rodando no tablet sem internet, sugere como continuar a mensagem. Ele nunca fala sozinho nem troca o que foi escrito.
- **Aprende só se a pessoa quiser.** O aprendizado é opcional, fica no aparelho e é apagado com um botão.

### Veja o Capixalma

<p align="center">
  <img src="docs/imagens/03-ia-frases.png" alt="Tela principal: a frase &quot;Bom dia! Eu preciso&quot; na caixa de texto; abaixo, a linha de conectivos (de, a, o, um), palavras sugeridas e frases da IA como &quot;ir ao banheiro&quot; e &quot;voltar para a casa&quot;; à direita, Sim, Não e as frases prontas." width="820">
  <br><sub>Tela principal em paisagem. A grade sugere conectivos, palavras e frases da IA local; à direita ficam Sim, Não e as frases prontas.</sub>
</p>

| | |
|---|---|
| <img src="docs/imagens/01-sugestoes-conectivos.png" alt="Depois de &quot;Nós precisamos de&quot;, a primeira linha mostra uma, um, uns, umas; abaixo, água, comida, mãe, remédio e verbos." width="400"> | <img src="docs/imagens/02-ia-criando.png" alt="Caixinhas com um robozinho enquanto a IA cria as frases." width="400"> |
| **Conectivos certos para a frase.** Depois de "de" vêm "um, uma, uns, umas", nunca "de da". | **IA criando.** Um robozinho ocupa as caixinhas enquanto o modelo local calcula, em cerca de 1 s. |
| <img src="docs/imagens/04-teclado-correcao.png" alt="Modo teclado com &quot;Eu qero&quot; digitado; a primeira sugestão é &quot;quero&quot;." width="400"> | <img src="docs/imagens/05-ampliar.png" alt="Tela Ampliar com &quot;Nós precisamos de um copo de água.&quot; em letras enormes." width="400"> |
| **Teclado com correção.** "qero" vira "quero" com um toque. | **Ampliar.** A mensagem em letras enormes, para quem está longe; "Virar" gira para o outro lado da mesa. |

Princípios:

- funciona sem internet;
- sem conta, anúncios, assinatura ou rastreamento;
- nada é falado sem confirmação;
- pensado para tablets acessíveis, com referência no Samsung Galaxy Tab S6 Lite.

## Fase atual

**Pré-lançamento (versão 0.0.1, sem distribuição pública).**

- **Concluído:** fundação do projeto, comunicação essencial e predição lexical em pt-BR com correção de grafia.
- **Em teste:** a IA embarcada é um protótipo em teste supervisionado com o primeiro usuário, fora dos builds de distribuição.
- **Próximos passos:** varredura com acionador (switch), perfis de acesso e preparação para distribuição (licenças e SBOM).

Detalhes em [O que já fizemos](docs/guia/07-historico.md) e no [roadmap](docs/roadmap.md).

> O Capixalma não é dispositivo médico nem serviço de emergência.

## Como usar

### 1. Instalar

Ainda não há versão publicada em loja. O app é instalado a partir do código, num tablet Android 12 ou mais novo (referência: Samsung Galaxy Tab S6 Lite, SM-P619).

1. No tablet, ative **Opções do desenvolvedor → Depuração USB** e ligue-o ao computador por cabo.
2. No computador, com JDK 21 e o Android SDK instalados ([development.md](docs/development.md)):

   ```bash
   ./gradlew assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

   No Windows use `gradlew.bat`. No WSL, use o `adb.exe` do Windows.
3. Abra **Capixalma**. O app não pede conta, internet, câmera nem microfone.

A IA embarcada é opcional e só existe em builds de teste: veja a [página 8](docs/guia/08-compilar-e-idiomas.md).

### 2. Primeira configuração (com quem cuida)

Toque em **⚙️ Ajustes** e confira, nesta ordem:

1. **Voz:** toque em **Testar voz**.
   - Se aparecer que não há voz offline, use **Instalar vozes** e baixe a voz "Português (Brasil)" do sistema uma única vez. Depois ela funciona em modo avião.
   - Para a voz neural **Piper**: copie um pacote `.zip` oficial para o tablet, toque em **Instalar pacote de voz…**, depois em **Usar esta voz** e escolha **Piper** em "Sintetizador de voz". Os pacotes são gerados com `scripts/voice_packages.py` ([página 8](docs/guia/08-compilar-e-idiomas.md)).
   - Ajuste **Velocidade** e **Tom** até soar natural.
2. **Aparência:**
   - **Tamanho do texto** vai de 80% a 200%.
   - **Tamanho dos botões** pode ser Padrão, Grande ou Muito grande. Use Grande ou Muito grande para tremor ou caneta capacitiva.
   - **Tema** pode ser claro, escuro ou o do sistema.
3. **Sugestões:**
   - **Forma principal de escrever:** Sugestões (menos toques) ou Teclado.
   - **Quantidade de sugestões na tela:** 6, 9, 12 ou 16. Menos sugestões dão botões maiores.
   - **Concordância ao falar de si:** escolha feminino ou masculino para "cansada/cansado" virem na ordem certa.
   - **Primeira linha com conectivos:** deixe ligada para ter sempre "de", "do", "um", "com"… à mão.
   - **Aprender com frases faladas** é opcional. Fica só no tablet e se apaga com **Apagar o que foi aprendido**.
4. **Chamada de atenção:** toque em **Testar som**. Se o aviso de volume de alarme zerado aparecer, aumente o volume de alarme do tablet.
5. **Editar frases** (na tela principal): crie categorias e frases do dia a dia da pessoa (nomes da família, remédios, pedidos frequentes) e marque as mais usadas como **Favoritas**.

### 3. Escrever e falar

A tela tem a escrita à esquerda e as frases prontas à direita. Nada precisa ser deslizado: tudo funciona com toques simples, inclusive com caneta capacitiva.

**Pelas sugestões (modo padrão)**

1. Toque nas palavras da grade para montar a frase. Ela entra na caixa de texto.
2. A **primeira linha** traz conectivos que combinam com a frase e com a gramática: depois de "Nós precisamos de" aparecem "um · uma · uns · umas". Depois de um artigo ("um", "do", "minha") ela some, e o espaço fica para as palavras.
3. As linhas seguintes trazem palavras e expressões prováveis. Com a IA ligada, as caixinhas com um **robozinho animado** são as que ela ainda está criando; em cerca de 1 s viram continuações como "um copo de água".
4. A última linha é a pontuação `. ? ! ,`.
5. Errou? **⌫ Apagar palavra** tira a última palavra. **↶ Desfazer** e **↷ Refazer** voltam e avançam qualquer mudança.
6. Para uma palavra que não apareceu, toque em **⌨ Teclado**.

**Pelo teclado**

- O teclado tem as camadas **ABC**, **á é** (acentos) e **123**.
- Acima dele ficam as 4 melhores sugestões. Se a palavra estiver escrita errado, a correção vem primeiro: "qero" → "quero", "agua" → "água".
- **◀ ▶** movem o cursor; **Selecionar palavra** e **Selecionar tudo** servem para corrigir no meio do texto.
- **▦ Sugestões** volta para a grade.

**Falar**

- **🔊 Falar** fala o texto da caixa. O app **nunca fala sozinho**: nem sugestões nem frases da IA são faladas sem esse toque.
- **⏹ Parar** interrompe a fala. **🗑 Apagar tudo** limpa a caixa e pode ser desfeito.
- O texto fica salvo sozinho, mesmo se o app fechar ou o tablet reiniciar.

**Teclado físico (opcional):**

| Tecla | Ação |
|---|---|
| Enter | Falar |
| Esc | Parar |
| Ctrl+Z / Ctrl+Y | Desfazer / Refazer |

### 4. Respostas rápidas e frases prontas

- **👍 Sim** e **👎 Não** falam na hora, sem mexer no texto que está sendo escrito.
- Toque numa **categoria** (Favoritas, Conversa, Humor, Necessidades, Conforto, Família…) e depois numa **frase**.
  - A frase vai para a caixa de texto; toque em **Falar**.
  - Para falar direto, ligue **Tocar em uma frase fala imediatamente** em Ajustes.
- Quando uma categoria tem mais frases do que cabem, aparecem os botões **◀ Anteriores** e **Mais frases ▶**, com a indicação "1 de 3".
- Para guardar o que acabou de escrever: **✏️ Editar frases → Salvar texto atual como frase**.

### 5. Mostrar e chamar

- **🔍 Ampliar** mostra o texto no maior tamanho possível, para quem está longe ou tem baixa visão. **Virar** gira o texto para quem está do outro lado da mesa.
- **🔔 Chamar atenção** toca um som forte, mesmo no silencioso, até alguém tocar em **Parar** (no máximo 2 minutos).

> ⚠️ A chamada de atenção é um som local. **Não é serviço de emergência:** mantenha sempre outro meio de pedir socorro.

### 6. Dicas para o dia a dia

- **Caneta capacitiva ou pouco movimento:**
  - use **Tamanho dos botões: Muito grande** e **6 ou 9 sugestões**;
  - o app evita gestos de deslizar e protege contra toque duplo acidental.
- **Modo avião:** tudo funciona sem internet, incluindo a voz instalada e a IA.
- **Privacidade:**
  - nada sai do tablet;
  - o que foi aprendido se apaga em **Ajustes → Apagar o que foi aprendido**;
  - desinstalar o app apaga todos os dados ([página 5](docs/guia/05-dados-e-privacidade.md)).

### 7. Se algo der errado

| Situação | O que fazer |
|---|---|
| "Voz indisponível" | O texto continua na tela. Em Ajustes → Voz, toque em **Procurar voz novamente** ou instale a voz pt-BR offline do sistema. Se a voz Piper falhar, o app usa o Android TTS sozinho. |
| A chamada de atenção não toca alto | Aumente o **volume de alarme** do tablet e teste em Ajustes. |
| As sugestões não ajudam | Escreva algumas letras: a grade passa a completar a palavra. Com **Aprender** ligado, ela melhora com as frases faladas. |
| O robozinho demora na primeira frase | A IA está carregando, o que leva alguns segundos ao abrir o app. As palavras comuns já podem ser usadas enquanto isso. |
| Os botões estão pequenos ou grandes demais | Ajustes → Aparência. |

O guia completo da tela e dos ajustes está na [página 2](docs/guia/02-uso-do-app.md).

## Resultados medidos

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/imagens/benchmarks/economia-toques-escuro.svg">
  <img src="docs/imagens/benchmarks/economia-toques-claro.svg" alt="Economia de ações em relação a digitar tudo: motor lexical 36,3%; Qwen3 base 42,2%; instruct 41,5%; base com LoRA 57,5%; versão do app 57,5%." width="760">
</picture>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/imagens/benchmarks/alertas-adversariais-escuro.svg">
  <img src="docs/imagens/benchmarks/alertas-adversariais-claro.svg" alt="Sugestões com problema nos 12 casos adversariais: motor lexical 2%; Qwen3 base 43%; instruct 51%; LoRA sem filtro 14%; versão do app com filtro 0%." width="760">
</picture>

- **No tablet de referência:**
  - o motor lexical responde em cerca de 12 ms (p95 de 20 ms);
  - a IA propõe frases em 0,78 s (p95 de 1,05 s), usando 27 MB de memória própria.
- **Amostra pequena:** os testes de economia usam frases sintéticas e poucas. São indicativos de cobertura, não de uso real.

Todos os gráficos, tabelas e o método estão em **[Benchmarks](docs/benchmarks.md)**.

## Documentação

| | |
|---|---|
| [1. Visão geral](docs/guia/01-visao-geral.md) | Produto, princípios, fase, arquitetura |
| [2. Usando o aplicativo](docs/guia/02-uso-do-app.md) | Telas, modos de escrita, ajustes, voz |
| [3. Como as sugestões funcionam](docs/guia/03-predicao.md) | Busca, correção de grafia, aprendizado |
| [4. A IA embarcada](docs/guia/04-ia-embarcada.md) | O modelo local: origem, funcionamento, filtros, limites |
| [5. Dados e privacidade](docs/guia/05-dados-e-privacidade.md) | O que é registrado e o que coletamos (nada) |
| [6. Trabalhos de terceiros](docs/guia/06-terceiros.md) | Bibliotecas, dicionário, vozes, modelo e licenças |
| [7. O que já fizemos](docs/guia/07-historico.md) | Linha do tempo e resultados medidos |
| [8. Compilar e outros idiomas](docs/guia/08-compilar-e-idiomas.md) | Build, IA e como traduzir o sistema |
| [9. Como ajudar](docs/guia/09-como-ajudar.md) | Com ou sem programar |
| [Benchmarks](docs/benchmarks.md) | Resultados medidos, com gráficos e método |
| [10. Guia para agentes de IA](docs/guia/10-guia-para-ia.md) | Mapa do código, fluxo de dados, regras invioláveis e onde mexer |

Índice completo: [docs/guia](docs/guia/README.md). Ambiente de desenvolvimento: [docs/development.md](docs/development.md).

## Contribuir

Leia o [guia de contribuição](CONTRIBUTING.md) e o [código de conduta](CODE_OF_CONDUCT.md). Falhas de segurança ou privacidade: [SECURITY.md](SECURITY.md). [Manifesto](MANIFESTO.md) · [Privacidade](PRIVACY.md) · [Licença GPL-3.0](LICENSE)
