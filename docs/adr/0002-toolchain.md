# ADR 0002 — Toolchain e configuração de build
Status: proposta para revisão do mantenedor. Data: 2026-12-04.

## Versões (verificadas em 2026-12-04)
| Componente | Versão | Fonte |
|---|---|---|
| Gradle (wrapper) | 9.7.0, SHA-256 `84fbba45…873ae` fixado | https://services.gradle.org/versions/all |
| Android Gradle Plugin | 9.3.3 | https://developer.android.com/build/releases/agp-9-3-0-release-notes |
| Kotlin (KGP + plugin Compose) | 2.4.21 | https://kotlinlang.org/docs/gradle-configure-project.html |
| JDK do Gradle | 21 (gradle/gradle-daemon-jvm.properties) | AGP 9.3 exige JDK ≥ 17 |
| Bytecode | Java 17 | |
| compileSdk / targetSdk / minSdk | 37.1 / 37 / 31 | AGP 9.3 suporta até API 37 |
| Compose BOM | 2026.11.01 (Compose 1.13) | https://dl.google.com/android/maven2/androidx/compose/compose-bom/maven-metadata.xml |
| activity-compose / core-ktx / lifecycle | 1.13.0 / 1.19.1 / 2.11.0 | Google Maven |
| kotlinx-coroutines | 1.11.0 (Apache-2.0) | Maven Central; SHA-1 conferido |
| Room (+ plugin Gradle) | 2.8.5 | Google Maven (Sprint 001, ADR 0006) |
| KSP | 2.3.14 (exige KGP ≥ 2.2.10, AGP ≥ 8.12) | Maven Central, notas em github.com/google/ksp/releases |
| DataStore Preferences | 1.3.0 | Google Maven |
| lifecycle-viewmodel-compose | 2.11.0 | Google Maven |
| junit / androidx.test ext / runner | 4.13.2 / 1.3.0 / 1.7.0 | Maven Central / Google Maven |

## Justificativa
- A matriz fica **dentro das faixas testadas** das tabelas oficiais: AGP 9.3 exige Gradle ≥ 9.5.0; KGP 2.4.20–2.4.21 é testado com Gradle ≤ 9.7.0 e AGP ≤ 9.3.1 (o 9.3.3 é patch da mesma linha). AGP 9.5.3 + KGP 2.5.0 eram mais novos, mas o AGP 9.5 fica fora da faixa testada do KGP 2.5.0 (AGP ≤ 9.4.1).
- Kotlin 2.5.0 e Compose BOM 2026.12.00 foram publicados em 2026-12-02. Foram descartados por enquanto (menos de duas semanas de maturidade). O Dependabot vai propor as atualizações.
- Compose 1.13 exige compileSdk 37.1 (metadado AAR). O targetSdk segue 37, porque o compileSdk não muda comportamento em tempo de execução.
- O AGP 9 tem Kotlin embutido. `org.jetbrains.kotlin.android` não é aplicado. O plugin Compose declarado na raiz alinha o KGP em 2.4.21.

## Segurança e qualidade
- Dependency verification (`gradle/verification-metadata.xml`, SHA-256): artefato alterado ou desconhecido quebra o build. Gerado a partir de downloads HTTPS dos repositórios oficiais (confiança no primeiro uso).
- Repositórios só em `settings.gradle.kts` (`FAIL_ON_PROJECT_REPOS`), com filtro de grupos para o Google Maven.
- O manifesto remove `INTERNET` mesmo que uma biblioteca a declare. `scripts/check-manifest-permissions.sh` barra no CI qualquer permissão nova.
- `allowBackup=false` e `data_extraction_rules` excluem tudo de backup em nuvem e de transferência entre aparelhos.
- Release com R8 (`isMinifyEnabled`, `isShrinkResources`), sem signingConfig no repositório e sem o blob de metadados de dependências do Google Play (`dependenciesInfo`).
- Kotlin `allWarningsAsErrors`; lint com `warningsAsErrors` e `checkDependencies` (o AGP 9.3 sempre gera SARIF); domínio com `explicitApi()`.
- StrictMode (detectAll/log) só em builds depuráveis.
- CI com `contents: read`, ações fixadas por SHA, `persist-credentials: false`, validação do wrapper e cache somente leitura fora da `main`.
- Cores dinâmicas desativadas: a paleta de alto contraste é previsível.

## Consequências
- PRs do Dependabot para Gradle falham até alguém regenerar a verificação (ver docs/development.md). É uma revisão humana intencional.
- Os checks de lint `GradleDependency`, `NewerVersionAvailable` e `AndroidGradlePluginVersion` estão desativados para o lint ser determinístico. Atualizações vêm pelo Dependabot.
- O teste instrumentado compila no CI, mas só roda com dispositivo ou emulador.
