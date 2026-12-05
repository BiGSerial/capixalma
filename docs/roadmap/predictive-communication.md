# Próxima fase — Comunicação preditiva

## Instruções ao agente
Após estabilizar a síntese de voz, inspecione developed e as branches de comunicação existentes. Preserve o trabalho em andamento, siga a arquitetura e convenções reais do projeto. Crie uma branch feature/predictive-communication a partir da base integrada apropriada. Não faça merge em main. Não adicione coautoria automática. Registre decisões técnicas e abra PR para developed após testes.

## Objetivo
Reduzir ações motoras necessárias para comunicação livre em português brasileiro. A interface principal deve permitir construir frases sem digitar letras, com teclado convencional sempre disponível. Capixalma permanece livre, gratuito, GPL-3.0, privado e offline-first.

## Escopo inicial
- Modo preditivo com composição editável e sugestões de palavras, artigos, pronomes, verbos, preposições, contrações, expressões e frases completas.
- Inícios variados: Eu, Você, Nós, Quero, Preciso, Estou, Não, perguntas, saudações e assuntos livres. Não limitar comunicação a necessidades clínicas.
- Considerar toda a frase, não somente última palavra. Ex.: Eu > gostaria de > beber > um > copo de água; Estou > com > dor > na > cabeça; Você > pode > me ajudar > ?.
- Implementar concordância de gênero/número, conjugação e contrações básicas PT-BR. Não bloquear construções incomuns; teclado permite qualquer texto.
- Sugestões em posições estáveis, alvos grandes, contraste, acessibilidade, navegação por foco, compatibilidade com futuros adaptadores ópticos. Não mover alvos durante seleção; atualizar após confirmação. Configuração de quantidade/tamanho conforme dispositivo.
- Seleção acrescenta texto sem falar automaticamente. Permitir desfazer, editar, limpar com proteção contra acionamento acidental, alternar teclado preservando composição, escolher pontuação e falar explicitamente via abstração TTS existente. Frases urgentes acessíveis sem depender de predição.
- Nunca alterar silenciosamente texto confirmado, inventar intenção ou enviar fala sem autorização.

## Arquitetura
Criar contrato PredictionEngine independente de UI/TTS, com entrada de composição, contexto opcional e locale; saída de candidatos com texto, intervalo de edição, tipo, pontuação de ranking e identificador estável. Separar regras morfossintáticas, léxico, ranking estatístico e armazenamento pessoal. Definir interfaces substituíveis para futura inferência local. Usar stack e persistência existentes; avaliar n-gramas e regras simples antes de introduzir dependências pesadas. Sem LLM obrigatória nesta fase.
- Léxico inicial extensível e versionado; documentar origem/licença de dados e compatibilidade GPL-3.0. Não distribuir corpus/modelos sem licença verificada.
- Aprendizado pessoal local e opcional: frequência e recência de expressões explicitamente confirmadas, com desativação e exclusão do histórico. Sem telemetria ou transmissão. Contextos temporais e IA semântica ficam para fases seguintes.
- Processamento assíncrono cancelável, descarte de resultados obsoletos e fallback local determinístico. Não bloquear UI.

## Entregas incrementais
1. Inventário da arquitetura e ADR com alternativas, dependências e riscos.
2. Motor determinístico e léxico PT-BR com testes unitários.
3. Interface de composição e integração com teclado/TTS.
4. Ranking estatístico local e personalização opcional.
5. Testes de acessibilidade, offline e desempenho; documentação e PR.

## Aceite
- Construir as frases dos exemplos sem teclado; testar negação, perguntas, plurais, gênero, contrações e frases não previstas via teclado.
- Alternar modos e desfazer sem perda de texto; confirmar que nenhuma sugestão aciona fala.
- Funcionar em modo avião após instalação, inclusive sem histórico; preservar comunicação básica se motor falhar.
- Testar persistência, exclusão e desativação de aprendizado; não registrar texto pessoal em logs.
- Testar navegação por foco e estabilidade dos alvos, rotação e tamanhos de tela.
- Medir ações por frase versus teclado, taxa de sugestões úteis, latência p50/p95 e memória em tablet alvo; não alegar ganhos clínicos sem validação. Meta inicial proposta: p95 de sugestões abaixo de 200 ms no dispositivo alvo, sujeita a medição.
- Executar testes existentes e novos; reportar comandos, resultados, limitações e pendências. Não declarar validação física se não houver dispositivo disponível.

## Fora de escopo
Integração de pesos de LLM, APIs pagas, reconhecimento óptico novo, alteração da voz, captura ambiental e contexto clínico automático. A preparação separada de dados sintéticos, benchmark, ajuste experimental e auditoria de licença/runtime está em docs/roadmap/llm-prediction-preparation.md. Não usar dados pessoais nessa preparação. Qualquer integração continua opcional, offline, com fallback determinístico, depois de avaliação e revisão.

