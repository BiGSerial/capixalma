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
- Inicialização a frio (`am start -W -S`): TotalTime 1177 ms e 1056 ms (2 amostras).
- Memória: TOTAL PSS ~92 MB (debug).

Observações:
- A conexão USB cai sob tráfego maior (`error: closed`) e volta sozinha; o log do Windows mostra o aparelho sendo reconhecido de novo. Suspeita: cabo ou porta. Para medições confiáveis, trocar o cabo ou usar a Depuração por Wi-Fi.
- `./gradlew connectedDebugAndroidTest` não enxerga o aparelho no WSL (o ADB do Linux não tem USB). Usar `adb.exe install` + `am instrument` ou usbipd-win (ver docs/development.md).
- Com ~3,4 GiB de RAM e ~1,4 GB livres, a meta provisória de ≤1 GB de PSS com modelo neural (architecture.md) é arriscada; revisar na Sprint 005.

## Pendências e limitações
- Baseline de desempenho em build release (com perfil de baseline) e com mais amostras: pendente.
- **CI ainda não executado no GitHub**: falta push, que depende de autorização.
- Aviso do build: `libandroidx.graphics.path.so` não é removido de símbolos porque o NDK não está instalado. O efeito é só alguns KB a mais no APK.
- Inventário SPDX/SBOM e auditoria de licenças transitivas: necessários antes de qualquer distribuição. Não foram feitos nesta sprint.
- Namespace `br.com.capixalma` segue provisório.
