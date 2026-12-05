# Identidade visual — Capixalma

## Essência

**Capixalma** une a origem capixaba a uma proposta acolhedora e universal. A marca deve transmitir presença, dignidade, autonomia e continuidade. É uma ferramenta de comunicação assistiva; a pessoa usuária permanece autora de cada mensagem.

- **Slogan da marca:** “A liberdade de continuar sendo.”
- **Mensagem de abertura:** “Minha voz pode mudar. Meu direito de ser ouvido, jamais.”
- **Princípios visuais:** humano, sereno, brasileiro, claro e acessível.

## Símbolo e ícone

O símbolo combina uma curva aberta, que sugere continuidade e a inicial C, com linhas de mar e voz. O ponto coral representa presença e expressão. Não usar ícones de boca, cérebro, cruz médica, pessoa em cadeira de rodas ou balão de fala genérico como símbolo principal.

Arquivo mestre: `assets/brand/capixalma-icon.svg`.

Para ícones Android adaptativos, usar a forma do símbolo como foreground vetorial e fundo sólido `#174E5A`; manter toda a arte dentro da área segura central de 66% do canvas. Não embutir o retângulo arredondado do SVG no foreground adaptativo: o launcher aplica a máscara. O SVG atual com fundo arredondado serve como referência e preview; exportações nativas devem separar foreground e background.

## Paleta

| Uso | Cor | Hex |
| --- | --- | --- |
| Azul petróleo — marca e fundos escuros | Azul Atlântico | `#174E5A` |
| Azul petróleo profundo — texto em fundo claro | Profundidade | `#103642` |
| Verde água — voz, ondas e seleção | Maré | `#75D5D0` |
| Coral — ponto de presença e destaque pontual | Coral | `#E99398` |
| Branco quente — símbolo e superfícies claras | Areia clara | `#F7F4EC` |
| Texto principal em fundo claro | Grafite azulado | `#17343B` |

Usar texto escuro sobre verde água e coral. Branco quente deve ser usado sobre azul petróleo. Não usar coral ou verde água como texto pequeno sobre fundo branco. Cor nunca deve ser o único indicador de estado; combinar com texto, forma ou ícone. Conferir contraste WCAG antes de definir tokens finais do Compose.

## Tipografia e componentes

Preferir fonte sans-serif legível já disponível no Android; usar pesos regulares e semibold, evitar letras condensadas, caixa alta extensa, itálico decorativo e parágrafos centralizados longos. A marca pode usar peso semibold com espaçamento natural. Não tornar uma fonte baixada da internet requisito.

Usar superfícies calmas, bordas arredondadas moderadas, espaçamento generoso e alvos de toque de pelo menos 48 dp (preferência configurável de 64–80 dp conforme os requisitos). Manter tamanhos de texto escaláveis e contraste alto. Evitar animações contínuas, brilho, parallax ou movimento que distraia.

## Abertura do aplicativo

Sequência proposta:

1. **Entrada do Android:** splash nativa breve, com ícone central e fundo azul petróleo. Não atrasar a inicialização só para tocar uma animação.
2. **Primeiro uso:** tela de boas-vindas com o símbolo e o nome **Capixalma**. Em seguida, apresentar a mensagem exata: “Minha voz pode mudar. Meu direito de ser ouvido, jamais.” Exibir botão grande **Começar**; a frase deve permanecer até a pessoa avançar, sem temporizador automático.
3. **Aberturas seguintes:** ir direto ao compositor e restaurar o rascunho. Não repetir a introdução nem bloquear a comunicação cotidiana.

A sequência pode usar uma transição curta de opacidade entre marca e mensagem, respeitando a configuração de movimento reduzido. Deve ser totalmente navegável por toque, teclado e futuros métodos de acesso por switch ou olhar. A ação de falar permanece explícita e nunca é disparada pela abertura.

## Uso da marca

- Manter proporção, respiro e legibilidade do símbolo.
- Usar o slogan junto à marca em materiais institucionais; não reduzir para caber em ícones.
- O nome é escrito **Capixalma**, com C maiúsculo.
- Não redesenhar as curvas em cada tela; reutilizar o vetor mestre.
- Não alterar a frase de abertura sem decisão do mantenedor.
- A identidade não deve sugerir que a tecnologia fala no lugar da pessoa.

## Implementação

Esta especificação orienta o sistema visual e as futuras telas. A integração com Android deve gerar recursos vetoriais adaptativos e tokens do design system durante a sprint autorizada; não introduzir dependência ou serviço remoto para renderizar a marca.
