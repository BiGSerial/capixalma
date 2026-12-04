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

## Pendências e limitações
- **Homologação física pendente**: nenhum SM-P619 conectado (ADB Linux e Windows sem dispositivos). Os dados de SoC, ABI, SDK e memória não foram coletados.
- **Teste instrumentado não executado**: falta dispositivo, e o emulador não foi instalado (usuário fora do grupo `kvm` no WSL). Ele compila no CI.
- **CI ainda não executado no GitHub**: falta push, que depende de autorização.
- Aviso do build: `libandroidx.graphics.path.so` não é removido de símbolos porque o NDK não está instalado. O efeito é só alguns KB a mais no APK.
- Inventário SPDX/SBOM e auditoria de licenças transitivas: necessários antes de qualquer distribuição. Não foram feitos nesta sprint.
- Namespace `br.com.capixalma` segue provisório.
