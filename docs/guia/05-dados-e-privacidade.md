# 5. Dados: o que o sistema registra e o que coletamos

[← 4. A IA embarcada](04-ia-embarcada.md) · [Índice](README.md) · [6. Trabalhos de terceiros →](06-terceiros.md)

**Resumo:** o Capixalma **não coleta nada**. Não existe servidor, conta, telemetria nem permissão de internet. Tudo o que está abaixo fica no próprio tablet. Só sai de lá se alguém com acesso ao aparelho copiar os arquivos (por exemplo o mantenedor, por cabo USB, durante um teste supervisionado).

## O que fica guardado no aparelho

| Dado | Quando existe | Onde | Conteúdo | Como apagar |
|---|---|---|---|---|
| Frases e categorias | Sempre | Room `capixalma.db` (tabelas `category`, `phrase`) | Texto das frases, ordem e favoritas | Editar frases → Excluir |
| Rascunho | Sempre | Room, tabela `draft` (uma linha) | O texto sendo escrito e a posição do cursor. **Não há histórico de conversas.** | Apagar tudo |
| Ajustes | Sempre | DataStore `settings.preferences_pb` | Preferências como tema, tamanho, voz e quantidade de sugestões | Limpar dados do app |
| Aprendizado pessoal | **Só se ligado** (desligado por padrão) | Room, tabela `learned_sequence` | Sequências de até 3 palavras das mensagens **faladas**, com contagem e data do último uso. Até 20.000 linhas; as mais antigas saem primeiro. Sequências com palavra inexistente não são guardadas. | Ajustes → Apagar o que foi aprendido |
| Memória da IA | **Só no protótipo e com o aprendizado ligado** | `noBackupFilesDir/llm/memoria.txt` | Texto das últimas 20 mensagens faladas, usado como contexto do modelo. Mensagens com palavras inexistentes são descartadas. | O mesmo botão "Apagar o que foi aprendido" |
| Vozes Piper | Se instaladas | `noBackupFilesDir/piper/` | Arquivos de voz verificados | Ajustes → Voz → Excluir |
| Modelo da IA | Só no protótipo | `noBackupFilesDir/llm/model.gguf` | Pesos do modelo (cerca de 270 MB), sem dados pessoais | Desinstalar ou `install_llm_model.sh` |
| Registro de toques | Só no protótipo | `Android/data/<pacote>/files/llm/toques-<data>-<n>.json` | **Só números**; ver abaixo | Apagar o arquivo pelo cabo USB |

O backup automático do Android está **desligado** (`allowBackup="false"`, com todas as áreas excluídas de backup em nuvem e transferência entre aparelhos). O conteúdo de comunicação não vai para o Google Drive.

## O que nunca é registrado

- O texto não aparece em logs. Os registros de desempenho (`CapixalmaPerf`) só têm nomes de métrica, durações e contagens: `prediction_latency=12ms`, `llm_native=751ms new_tokens=4`.
- Nada é gravado com câmera ou microfone; o app não pede essas permissões.
- Nenhum identificador do aparelho ou da pessoa é guardado.
- Nada é enviado: sem internet, sem analytics, sem relatórios de falha remotos.

## Registro de toques (protótipo de IA)

Este registro serve para responder uma pergunta: **como dizer o mesmo com menos toques?** Ele só existe nos builds de teste com o modelo instalado (`app/src/main/java/br/com/capixalma/usage/UsageRecorder.kt`).

Cada toque que muda o rascunho vira uma lista de 5 números:

```
["N", 7, 2, 5, 33]
  │   │  │  │   └─ décimos de segundo desde o toque anterior (pausas acima de 5 min contam como 5 min)
  │   │  │  └───── quantas frases da IA estavam visíveis
  │   │  └──────── quantas palavras a sugestão inseriu
  │   └─────────── posição na grade (-1 fora dela, ex.: faixa do teclado)
  └─────────────── tipo: L palavra · N sugestão da IA · T tecla · A apagar · D desfazer · P pontuação
```

Por mensagem falada também ficam o número de caracteres, de palavras e a duração. No total da sessão:

- mensagens apagadas sem falar e quantos toques se perderam;
- quantas frases prontas foram faladas;
- a economia em relação a digitar letra por letra.

**Não ficam:** texto escrito, sugerido ou falado; data e hora (só a data no nome do arquivo); identificadores. O mantenedor copia os arquivos por cabo (`ml/device/pull_usage.sh`) e os resume com `ml/scripts/analyze_usage.py`. As cópias no computador ficam em `ml/runs/uso/`, que é ignorada pelo Git, e devem ser apagadas depois da análise.

## Consentimento e testes com pessoas

- Os testes com usuários são supervisionados, com consentimento. O registro só tem contagens ([roteiro do piloto](../llm-patient-pilot.md)).
- Os dados de treino e de avaliação da IA são **sintéticos**, escritos ou gerados para o projeto. Nenhuma mensagem real de usuário foi usada para treinar o modelo.
- O repositório não contém dados pessoais, gravações, APKs nem pesos de modelo.

---

[← 4. A IA embarcada](04-ia-embarcada.md) · [Índice](README.md) · [6. Trabalhos de terceiros →](06-terceiros.md)
