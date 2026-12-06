# Ambiente de desenvolvimento

## Requisitos
- JDK 21 (o Gradle procura automaticamente, conforme `gradle/gradle-daemon-jvm.properties`).
- Android SDK com `platforms;android-37.1` e build-tools 36+. O AGP baixa o que faltar se as licenças estiverem aceitas.
- Android Studio estável recente, compatível com AGP 9.3.

Toolchain e justificativas: [ADR 0002](adr/0002-toolchain.md).

## Comandos
```bash
./gradlew assembleDebug test lint          # Definition of Done local
./gradlew assembleDebugAndroidTest         # compila testes instrumentados
./gradlew connectedDebugAndroidTest        # executa com dispositivo/emulador conectado
./gradlew assembleRelease && scripts/check-manifest-permissions.sh
./gradlew assembleProfile                   # release otimizado assinado com chave debug, só para medir
```
Testes instrumentados existem em `:app` (UI Compose com checagens de acessibilidade) e `:core:data` (Room, schema, upsert). Pelo ADB do Windows:
```bash
adb.exe shell am instrument -w -r br.com.capixalma.debug.test/androidx.test.runner.AndroidJUnitRunner
adb.exe shell am instrument -w -r br.com.capixalma.core.data.test/androidx.test.runner.AndroidJUnitRunner
```
No Windows (PowerShell/cmd), use `gradlew.bat` com os mesmos argumentos.

Protótipo de IA (frases por modelo local, fora do CI e do release): `ml/device/build_llama_android.sh` e depois `./gradlew -Pcapixalma.llm=true :app:assembleProfile`. Ver [guia, página 8](guia/08-compilar-e-idiomas.md#82-compilar-com-a-ia-protótipo).

APKs: `app/build/outputs/apk/`. O build debug usa `applicationId` `br.com.capixalma.debug` e pode ser instalado junto com o release.

## Linux / WSL2
1. Instale o JDK 21 (`sudo apt install openjdk-21-jdk`).
2. Instale o SDK em `~/Android/Sdk` (cmdline-tools) e crie `local.properties` com `sdk.dir=/home/<usuário>/Android/Sdk` (o arquivo é ignorado pelo Git).
3. Mantenha o repositório no sistema de arquivos do Linux (`~/...`), e não em `/mnt/c`. O I/O é muito mais rápido e os finais de linha ficam corretos.
4. `.gitattributes` força LF e mantém `gradlew.bat` em CRLF.

## Windows + Android Studio
- Abra a pasta do projeto. Com o código no WSL, use `\\wsl$\<distro>\home\...`, ou um clone separado no Windows, porque builds via `\\wsl$` são lentos.
- A IDE usa o mesmo wrapper e o mesmo catálogo de versões. Não aceite sugestões de upgrade do AGP pela IDE sem atualizar a ADR e a verificação de dependências.

## ADB a partir do WSL
O WSL2 não enxerga USB diretamente. Opções:
1. **ADB do Windows** (mais simples): use `/mnt/c/Users/<usuário>/AppData/Local/Android/Sdk/platform-tools/adb.exe` no WSL. Não rode dois servidores ADB ao mesmo tempo: o do Windows e o do Linux disputam a porta 5037.
2. **usbipd-win**: `usbipd bind`/`usbipd attach --wsl` encaminha o tablet ao Linux. Depois, use o `adb` do SDK Linux.
3. **Depuração por Wi-Fi** (Android 11+): `adb pair`/`adb connect` na mesma rede local.

Executar o teste instrumentado com o ADB do Windows:
```bash
adb.exe install -r -t <caminho Windows>\\app-debug.apk
adb.exe install -r -t <caminho Windows>\\app-debug-androidTest.apk
adb.exe shell am instrument -w -r br.com.capixalma.debug.test/androidx.test.runner.AndroidJUnitRunner
```
O `adb.exe` precisa de caminhos Windows (`wslpath -w`). Copiar os APKs para `%TEMP%` evita lentidão com `\\wsl$`.

Se a conexão cair com `error: closed`, veja `adb logcat | grep adbd`. Um `FUNCTIONFS_SUSPEND` indica que o PC está suspendendo a porta USB: troque de porta (prefira as traseiras) ou desative a suspensão seletiva de USB.

Instalar e abrir: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

### Coleta do SM-P619 (sem identificadores únicos)
```bash
adb shell getprop ro.product.model
adb shell getprop ro.build.version.sdk
adb shell getprop ro.product.cpu.abilist
adb shell getprop ro.soc.model
adb shell head -3 /proc/meminfo
```
Não registre serial, IMEI, `ro.serialno`, contas nem outros identificadores únicos.

## Vozes Piper (opcional)
Os pacotes de voz não ficam no repositório nem no APK. Para gerá-los a partir dos releases oficiais do sherpa-onnx, conferindo o SHA-256 de cada arquivo:
```bash
python3 -I scripts/voice_packages.py --out build/voice-packages --cache build/voice-cache
# --catalog imprime os hashes para regenerar engine/piper/.../VoiceCatalogData.kt
```
No app, em Ajustes, toque em "Instalar pacote de voz…" e escolha o ZIP. Benchmark no aparelho, fora do CI:
```bash
adb push build/voice-packages/*.zip /sdcard/Android/data/br.com.capixalma.debug/files/voice-packages/
adb shell am instrument -w -e class br.com.capixalma.VoiceBenchmarkTest \
  br.com.capixalma.debug.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/br.com.capixalma.debug/files/bench build/bench
```

## Atualizar dependências
1. Altere `gradle/libs.versions.toml` (ou aceite o PR do Dependabot).
2. Confirme a compatibilidade nas tabelas oficiais (AGP, Kotlin) e na data de publicação.
3. Regenere a verificação e revise o diff:
   ```bash
   # Cache Gradle vazio: com cache local, metadados já baixados (POM/BOM pais)
   # não são registrados e o CI, que começa do zero, falha na verificação.
   export GRADLE_USER_HOME=$(mktemp -d)
   ./gradlew --write-verification-metadata sha256 --no-configuration-cache \
     clean assembleDebug test lint assembleDebugAndroidTest assembleRelease
   unset GRADLE_USER_HOME
   ```
   Confira os artefatos novos no diff contra os checksums publicados no repositório de origem.
4. Atualize a ADR 0002.

## Predição (ADR 0008)
- `./gradlew :engine:prediction:test` roda as regras, o léxico e a avaliação de economia de ações (relatório em `engine/prediction/build/reports/prediction-eval.txt`).
- O léxico (`pt-BR.lex`) e o corpus semente (`pt-BR.seed`) ficam em `engine/prediction/src/main/resources/br/com/capixalma/engine/prediction/`. Ao editá-los, mantenha o cabeçalho de versão e licença e rode a avaliação: sugestões úteis e economia não devem cair sem justificativa.
- Benchmark no aparelho: `PredictionBenchmarkTest` (com tela desbloqueada). Os comandos estão em `docs/predictive-communication-report.md`.
