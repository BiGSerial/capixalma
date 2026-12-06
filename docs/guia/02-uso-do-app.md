# 2. Usando o aplicativo

[← 1. Visão geral](01-visao-geral.md) · [Índice](README.md) · [3. Como as sugestões funcionam →](03-predicao.md)

## Tela principal

Em paisagem, a escrita fica à esquerda (cerca de 60% da largura) e as frases prontas à direita.

**Topo**

| Botão | O que faz |
|---|---|
| Chamar atenção | Toca um som em laço, mesmo no modo silencioso, até alguém tocar em "Parar" (no máximo 2 min). O som é sintetizado no próprio app. **Não é serviço de emergência.** |
| Ampliar | Mostra o texto no maior tamanho que cabe na tela. "Virar" gira o texto 180° para quem está do outro lado da mesa. |
| Editar frases | Cria, renomeia e exclui categorias e frases, marca favoritas e salva o texto atual como frase. Excluir sempre pede confirmação. |
| Ajustes | Ver abaixo. |

**Rascunho**

- **Falar** fala o texto. **Parar** interrompe a fala. **Apagar tudo** limpa o rascunho, com proteção contra toque duplo.
- O rascunho é salvo sozinho, 300 ms depois da última edição. Ele volta mesmo depois de o app ser fechado ou o tablet reiniciar.

**Frases prontas**

- **Sim** e **Não** falam na hora, sem mexer no rascunho.
- As abas "Favoritas", "Conversa", "Humor", "Necessidades", "Conforto" e "Família" trazem cerca de 30 frases iniciais genéricas.
- **Nada precisa ser deslizado.** Quem usa caneta capacitiva ou tem pouco movimento nem sempre consegue rolar a tela.
  - As categorias quebram em linhas e ficam todas visíveis.
  - As frases aparecem em páginas do tamanho do espaço disponível, com os botões grandes **◀ Anteriores** e **Mais frases ▶** e a indicação "1 de 3". Do fim, a navegação volta para o começo.
- Tocar numa frase a coloca no rascunho. Há um ajuste para que ela seja falada direto.

## Duas formas de escrever

**Modo Sugestões** (padrão)
- Grade fixa com 6, 9, 12 ou 16 sugestões ([página 3](03-predicao.md)).
- **A primeira linha é só de conectivos**, escolhidos conforme a frase e a gramática: depois de "Nós precisamos de" aparecem "um · uma · uns · umas"; no começo da frase, "O", "A", "Meu", "Minha". Depois de um artigo ("um", "do", "minha") a linha some, e o espaço volta para as palavras. É desligável em Ajustes.
- Embaixo, a linha de pontuação `. ? ! ,`, com a mais provável destacada.
- Ferramentas: "Apagar palavra", "Desfazer", "Refazer" e "Teclado".

**Modo Teclado**
- Teclado próprio com as camadas ABC, "á é" e "123".
- Faixa com as 4 melhores sugestões. Uma correção de grafia, se houver, vem primeiro.
- Ferramentas: ◀ ▶ (mover o cursor), "Selecionar palavra", "Selecionar tudo", ↶ ↷ (desfazer e refazer) e "Sugestões". Os botões estreitos mostram só o ícone; o leitor de tela lê o nome completo.
- O teclado ocupa menos altura que a grade de sugestões, para a caixa de texto continuar com 2 a 3 linhas visíveis.

**Teclado físico**

| Tecla | Ação |
|---|---|
| Enter | Falar |
| Esc | Parar |
| Ctrl+Z / Ctrl+Y | Desfazer / Refazer |
| Ctrl+A | Selecionar tudo |
| Setas, Home, End | Mover o cursor |

## Ajustes

| Seção | Opções |
|---|---|
| Aparência | Tema; tamanho do texto (80–200%); tamanho dos botões (64, 80 ou 96 dp). |
| Escrita e frases | Maiúscula automática; tocar numa frase fala imediatamente. |
| Sugestões | Forma principal de escrever; quantidade de sugestões; concordância ao falar de si ("cansado"/"cansada"); **aprender com frases faladas** (opcional), com contagem e o botão **Apagar o que foi aprendido**. |
| Voz | Sintetizador: Android TTS ou Piper. Vozes Piper instaladas e instalação de pacote. Velocidade e tom. Testar voz. Atalhos para os ajustes de voz do sistema. |
| Chamada de atenção | Testar o som; aviso se o volume de alarme estiver zerado. |
| Sobre | Versão e licença. |

## Voz

- **Android TTS:** usa a voz pt-BR do sistema que funciona sem internet. Se não houver, o app indica como instalar. O texto continua na tela se a voz falhar.
- **Piper:** voz neural que roda no tablet, só em arm64.
  - **Pacotes:** cada voz vem num pacote `.zip` escolhido pelo seletor de arquivos do Android.
  - **Verificação:** o app confere o SHA-256 de cada arquivo contra um catálogo compilado no app. Um pacote alterado é recusado.
  - **Vozes do catálogo:** Cadu, Jeff e Faber ([página 6](06-terceiros.md)).
  - **Contingência:** se o Piper falhar antes de começar a falar, a mesma frase sai pelo Android TTS, sem falar duas vezes.

## Ícones

Os botões principais têm um ícone grande ao lado do rótulo, para serem reconhecidos de relance:

- 🔔 Chamar atenção · 🔍 Ampliar · ✏️ Editar frases · ⚙️ Ajustes
- 🔊 Falar · ⏹ Parar · 🗑 Apagar tudo
- ⌫ Apagar palavra · ↶ Desfazer · ↷ Refazer · ⌨ Teclado / ▦ Sugestões
- 👍 Sim · 👎 Não

O rótulo em texto continua visível: assim o botão não depende só do ícone ou da cor, e é o rótulo que o leitor de tela lê. Os desenhos são do Material Icons (Apache-2.0).

## Indicador da IA (só no protótipo)

- **Robozinho:** enquanto a IA cria as frases, as caixinhas reservadas para ela mostram um **robozinho animado**. Quando ela termina, ele dá lugar às frases. Se ela não tiver nada útil, as palavras comuns ocupam o lugar.
- **Contador:** no canto inferior do texto, em letra pequena e de **tamanho fixo** (não acompanha o ajuste "Tamanho do texto", que é para a interface de uso), aparece o que a IA está fazendo:

- `IA lendo o contexto… 64 de 120 tokens · 0,8 s`: calculando o contexto (mensagens aprendidas e rascunho);
- `IA pensando… 140 tokens (120 do contexto, 20 gerados) · 0,9 s`: gerando frases;
- `IA: 145 tokens (120 do contexto, 25 gerados) em 1,0 s`: terminou;
- `IA interrompida…`: a pessoa continuou escrevendo e o cálculo foi cancelado.

O cache faz a diferença: só os tokens novos do contexto são calculados. Normalmente são as últimas palavras digitadas. Detalhes na [página 4](04-ia-embarcada.md).

---

[← 1. Visão geral](01-visao-geral.md) · [Índice](README.md) · [3. Como as sugestões funcionam →](03-predicao.md)
