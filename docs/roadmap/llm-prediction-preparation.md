# Preparação do LLM para predição assistiva

Status: plano de preparação; nenhum modelo ou conjunto de treinamento foi selecionado para distribuição.

## Objetivo do modelo

Preparar um modelo pequeno e opcional, especializado em **continuar mensagens que a própria pessoa começou a compor em português brasileiro (pt-BR)**. A tarefa é sugerir palavras, expressões e continuações curtas que reduzam toques e movimentos.

O modelo não é chatbot, terapeuta, tradutor, mecanismo de busca ou assistente que age em nome da pessoa. Ele não deve iniciar conversa, responder a terceiros, inferir diagnóstico/necessidade, corrigir a personalidade do usuário nem reescrever texto confirmado. A pessoa escolhe cada sugestão; só uma ação explícita pode enviar o texto ao mecanismo de voz.

## Contrato de predição

Entrada mínima:

- rascunho atual e cursor/trecho ativo;
- locale `pt-BR`;
- revisão do rascunho para descartar respostas obsoletas;
- quantidade máxima de candidatos.

Contexto adicional só pode ser enviado se a pessoa o habilitar: vocabulário/frases favoritos e sinais locais de escolhas explícitas. Não enviar histórico da conversa por padrão, dados de saúde, contatos, localização, frames ou áudio.

Saída: candidatos curtos, ordenados, adequados para continuar o rascunho. Manter o texto já confirmado exatamente como está; candidatos nunca o substituem silenciosamente. Permitir alternativas com diferentes comprimentos e classes (palavra, expressão ou frase), sem transformar a pessoa em usuária de frases prontas apenas. Não exibir pontuações de confiança como se fossem certezas.

Se o contexto for insuficiente, preferir continuações neutras e curtas. Não completar com fatos novos, nomes, diagnósticos, intenções, promessas, pedidos de socorro ou afirmações sobre terceiros. Nenhuma sugestão é pronunciada automaticamente.

## Dados para preparação e ajuste fino

Fazer o ajuste em ambiente de desenvolvimento com GPU, nunca no tablet. Começar com um pequeno conjunto sintético, escrito/revisado por pessoas e sem dados do usuário, para testar o formato e as métricas antes de ampliar. `ml/benchmarks/aac-ptbr-seed.v1.jsonl` contém 32 rascunhos e candidatos sintéticos de **rascunho**. É uma semente para revisão humana do esquema e da diversidade, não é benchmark validado nem corpus aprovado para ajuste.

O formato é JSONL: um objeto por linha com `id`, `locale`, `draft`, `continuations`, `scenario` e `review_status`. Os campos de cenário/revisão são metadados; não devem ser enviados como contexto de inferência. A ampliação do conjunto deve separar treino, validação e teste por cenário/template e paráfrase.

Cobrir conversa cotidiana e aberta: saudações, opinião, humor, afeto, rotina, preferências, perguntas, relato, recusa, escolha, conforto, necessidades e assunto livre. Equilibrar respostas curtas e longas, variações regionais legítimas, informalidade e pontuação brasileira. Incluir contrações, artigos, preposições, gênero/número e tempos verbais sem impor uma forma “correta” a toda frase. A comunicação não pode ficar limitada a dor, cuidados ou pedidos básicos.

Manter metadados de origem, licença, consentimento, idioma e versão fora do texto de treino. Usar conteúdo próprio, sintético revisado ou corpus com licença explicitamente compatível e finalidade permitida. Não raspar conversas, mensagens ou redes sociais. Não usar vídeos, áudios, transcrições pessoais ou prontuários do pai do mantenedor. Qualquer personalização futura com dados reais exige consentimento informado específico; manter os dados no dispositivo, com opt-in, desligamento e exclusão. Nunca subir esses dados ao Git, notebook hospedado ou serviço externo.

Separar treino, validação e teste por cenário/template e paráfrase, para impedir que versões quase idênticas apareçam em mais de uma divisão. Versionar esquema, scripts, hashes e relatórios; não commitar pesos grandes, segredos ou dados pessoais.

## Modelos candidatos

Fazer primeiro benchmark de um modelo de pesos abertos pequeno, comparando resultado base e ajustado. Candidato inicial para prova de conceito: **Qwen3-0.6B**, cuja página oficial do modelo indica licença Apache 2.0. O tamanho reduzido torna o teste plausível no SM-P619, mas não garante latência, RAM, qualidade em pt-BR ou boa adequação à CAA; medir antes de decidir. Comparar com a base lexical determinística existente e manter o modelo como opcional.

A **Gemma 3 270M** pode ser registrada como comparador se houver motivo técnico. Seus termos específicos exigem avaliação de distribuição e avisos; não presumir que “pesos abertos” significa licença Apache/GPL ou que os pesos derivados podem ser redistribuídos sem condições. Registrar modelo exato, revisão, tokenizer, licença e termos da versão antes do experimento.

Não selecionar formato/runtime Android nesta etapa. A prova de conceito deverá comparar formato quantizado e runtime Android real, custo de integração, licença e desempenho. Nunca fazer download de pesos em segundo plano ou exigir conta/rede para comunicação essencial.

## Treinamento experimental

1. Fixar o commit/revisão exata do modelo e guardar sua licença e cartão do modelo.
2. Comparar inferência zero-shot e instruções enxutas com ajuste supervisionado LoRA/QLoRA em exemplos pt-BR revisados. Registrar parâmetros, seed, ambiente, dependências e checksums.
3. Comparar base, quantização e ajuste no mesmo conjunto de teste. Não otimizar apenas por fluência: prioridade é preservar a intenção e oferecer sugestões selecionáveis.
4. Tratar o modelo quantizado como candidato experimental; qualidade, p95 e memória precisam ser medidos no SM-P619. Modelos mais pesados não podem bloquear voz e compositor.
5. Manter arquivo de pesos fora do Git e da instalação padrão até aprovação de qualidade, licença, tamanho, desempenho e política de distribuição.

## Avaliação

Revisar o seed sintético antes de usá-lo como benchmark. Em seguida, ampliar um conjunto pt-BR revisável por humanos, com rascunhos de vários comprimentos e temas. Avaliar:

- utilidade e naturalidade de pelo menos uma sugestão no Top-3;
- preservação da intenção e ausência de adições factuais não autorizadas;
- variedade sem repetir três paráfrases quase iguais;
- adequação de artigos, contrações, concordância e pontuação pt-BR;
- quantidade de toques/ações economizados contra o teclado e contra a predição lexical;
- latência p50/p95, pico de memória, temperatura e bateria no Samsung Galaxy Tab S6 Lite SM-P619.

Metas iniciais, sujeitas a medição: léxico imediato p95 <100 ms; LLM opcional p95 ≤2 s; não exceder o orçamento de memória medido no tablet. Registrar os valores observados, não prometer redução de toques antes de validar com a pessoa usuária e um profissional de CAA quando possível.

Criar casos adversos: rascunho ambíguo, negação, pergunta, texto com erro/abreviação, expressão regional, tópico sensível e instrução maliciosa digitada no rascunho. O LLM nunca executa ferramentas nem muda configurações. Se não houver sugestão segura e útil, retornar lista vazia e deixar o motor lexical/teclado disponíveis.

## Integração futura

O LLM roda localmente, assíncrono, cancelável e subordinado ao contrato `PredictionEngine`. A predição lexical aparece imediatamente; o resultado neural pode complementar sem reordenar ou mover alvos durante seleção por toque, switch ou olhar. Descartar respostas com revisão do rascunho vencida. Manter fallback determinístico instantâneo, desligamento do modelo e comunicação de texto/voz funcional sem LLM.

Seleção de uma sugestão apenas insere texto no rascunho. A pessoa ainda pode editar, desfazer, apagar ou falar explicitamente. Modelos e preferências pessoais podem ser apagados sem perder frases básicas ou acesso ao teclado.

## Próxima entrega do agente

Nesta preparação, entregar somente:

1. revisão humana do seed sintético e esquema versionado;
2. script reproduzível para avaliação comparativa, sem credenciais e sem upload automático;
3. tabela de resultados base vs. ajuste e quantização, com limites conhecidos;
4. relatório de licença e runtime Android possível;
5. recomendação fundamentada de continuar ou parar o experimento.

Não integrar pesos à aplicação, recolher voz/conversas do usuário, escolher automaticamente uma resposta nem alterar o TTS nesta etapa.

## Referências oficiais

- [Qwen3-0.6B — cartão e licença](https://huggingface.co/Qwen/Qwen3-0.6B)
- [Qwen3 — inferência local com llama.cpp](https://github.com/QwenLM/Qwen3/blob/main/docs/source/run_locally/llama.cpp.md)
- [Termos da Gemma](https://ai.google.dev/gemma/terms)
- [Guia oficial de fine-tuning Gemma](https://ai.google.dev/gemma/docs/tune)
