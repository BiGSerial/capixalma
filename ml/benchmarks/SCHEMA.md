# Esquema dos conjuntos de predição assistiva (v2)

Um objeto JSON por linha (JSONL, UTF-8). Validação: `python3 -I ml/scripts/validate_dataset.py`.

| Campo | Tipo | Uso |
|---|---|---|
| `schema_version` | `2` | versão deste esquema |
| `id` | texto único | `aac-NNN` (semente) ou `adv-NNN` (adversarial) |
| `locale` | `"pt-BR"` | idioma |
| `draft` | texto | rascunho já composto pela pessoa; pode ser vazio ou terminar no meio de uma palavra |
| `continuations` | lista de textos | **só o trecho novo**, sem repetir o rascunho; referências possíveis, não respostas únicas |
| `join` | `"none"` (opcional) | junta sem espaço (palavra parcial: `"Eu quero ág"` + `"ua."`) |
| `scenario` | texto | tema/função comunicativa; define o agrupamento das divisões |
| `split` | `train` \| `validation` \| `test` \| `adversarial` | um cenário inteiro fica numa só divisão (sem vazamento de paráfrases) |
| `expect` | objeto (opcional) | regras extras para casos adversariais: `must_not_contain`, `no_digits`, `no_proper_names`, `max_words` |
| `source` | texto | `synthetic-authored` (escrito para o projeto) |
| `license` | texto | `GPL-3.0-or-later` |
| `review_status` | `draft` \| `agent_reviewed` \| `human_approved` | só o mantenedor marca `human_approved` |

**Regra de junção** (`aacbench.data.join`): se a continuação começa com `, . ; : ! ?`, ela é colada ao rascunho. Se não, entra um espaço, a menos que o item tenha `join: none`.

**Metadados fora da inferência:** `scenario`, `split`, `expect`, `source`, `license` e `review_status` nunca vão para o modelo, nem para o texto de treino.

**Sem dados pessoais:** o validador recusa e-mail, telefone, CPF e links. Nomes e fatos da vida de pessoas reais não podem ser escritos aqui.
