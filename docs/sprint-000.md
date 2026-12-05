# Sprint 000 — relatório
Data: 2026-12-04. Branch: `chore/architecture-foundation`.

## Entregue
- Wrapper Gradle 9.7.0 com checksum, catálogo de versões e verificação de dependências.
- `:app`: shell Compose acessível (título com semântica de heading, escala de fonte, retrato e paisagem, alto contraste claro/escuro), sem permissões de rede, câmera ou microfone, e teste instrumentado de inicialização.
- `:core:domain`: Kotlin puro, `Draft` com controle de revisão (base para descartar sugestões obsoletas) e 5 testes unitários.
- CI com permissões mínimas, lint estrito, auditoria de permissões do manifesto e Dependabot (Actions + Gradle).
- ADR 0002 (toolchain) e docs/development.md (WSL, Windows, ADB).

## Resultados (WSL2 Ubuntu, JDK 21, 2026-12-04)
`./gradlew clean assembleDebug test lint assembleDebugAndroidTest assembleRelease`: BUILD SUCCESSFUL.
- `:core:domain:test`: 5 testes, 0 falhas.
- lint: 0 erros e 0 avisos (com `warningsAsErrors`).
- APK release (R8, sem assinatura): ~1,2 MB. APK debug: ~31 MB (sem minificação).
- Manifestos mesclados: sem `android.permission.*`. A única permissão é a de assinatura interna `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, criada pelo AndroidX.

## Homologação física — SM-P619 (2026-12-04, ADB do Windows via WSL)
| Propriedade | Valor |
|---|---|
| ro.product.model | SM-P619 |
| Android / API | 14 / 34 |
| Patch de segurança | 2025-05-01 |
| ro.product.cpu.abilist | arm64-v8a, armeabi-v7a, armeabi |
| ro.soc.model | SM7125 (Qualcomm Snapdragon 720G), plataforma `atoll` |
| MemTotal | 3.590.120 kB (~3,4 GiB utilizáveis; ~1,39 GB disponíveis no momento da coleta) |
| Tela | 1200x2000 físico, 240 dpi; font_scale 1.1 |
| Gerenciamento | `dpm list-owners`: sem device/profile owner (não gerenciado) |
| TTS padrão | não configurado (`tts_default_synth` = null): verificar a voz pt-BR offline na Sprint 001 |

Execução no aparelho (APK debug, não otimizado; valores indicativos, não são baseline):
- `AppLaunchTest.abreShellComTituloAcessivel`: **OK (1 teste)** via `am instrument`.
- Inicialização a frio (`am start -W -S`), 8 amostras válidas: 1049–1139 ms, mediana ~1.100 ms.
- Memória: TOTAL PSS ~92 MB (debug).
- Inspeção visual por captura de tela, em paisagem (2000x1200) e retrato (1200x2000): conteúdo centralizado, respeitando a barra de status e a barra de tarefas da Samsung; tema escuro de alto contraste seguindo o sistema.

Observações:
- Queda da conexão ADB: o logcat do adbd mostrou `FUNCTIONFS_SUSPEND` seguido de `connection terminated`, ou seja, o PC suspendia a porta USB. Resolvido trocando de porta (20/20 comandos e 50 MB transferidos sem queda). Se voltar a acontecer, desativar a suspensão seletiva de USB do Windows ou usar a Depuração por Wi-Fi.
- `./gradlew connectedDebugAndroidTest` não enxerga o aparelho no WSL (o ADB do Linux não tem USB). Usar `adb.exe install` + `am instrument` ou usbipd-win (ver docs/development.md).
- Com ~3,4 GiB de RAM e ~1,4 GB livres, a meta provisória de ≤1 GB de PSS com modelo neural (architecture.md) é arriscada; revisar na Sprint 005.

## Pendências e limitações
- Baseline de desempenho em build release (com perfil de baseline) e com mais amostras: pendente.
- **CI ainda não executado no GitHub**: falta push, que depende de autorização.
- Aviso do build: `libandroidx.graphics.path.so` não é removido de símbolos porque o NDK não está instalado. O efeito é só alguns KB a mais no APK.
- Inventário SPDX/SBOM e auditoria de licenças transitivas: necessários antes de qualquer distribuição. Não foram feitos nesta sprint.
- Namespace `br.com.capixalma` segue provisório.
