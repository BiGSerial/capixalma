# ADR 0007 — Integração do Piper TTS via sherpa-onnx
Status: proposta para revisão do mantenedor. Data: 2026-12-04. Implementa o ADR 0005.

## Contexto
O ADR 0005 autorizou a prova de conceito e a integração condicionada do Piper como motor offline opcional, com o Android TTS como contingência. Este ADR registra como a integração foi feita, as licenças auditadas e as medições no SM-P619.

## Decisões
### Runtime
- `com.k2fsa.sherpa.onnx:sherpa-onnx-static-link-onnxruntime:1.13.8`: AAR oficial do release do GitHub (o sherpa-onnx não publica no Maven Central).
  - O repositório Ivy é exclusivo para esse único módulo (`exclusiveContent`).
  - O SHA-256 `b22c3fc1…9435471` está em `gradle/verification-metadata.xml` e confere com o digest do asset publicado no release v1.13.8 (consulta à API do GitHub).
- O app empacota só `arm64-v8a`. As `.so` das outras ABIs são excluídas em `packaging.jniLibs`, e nelas o app segue apenas com Android TTS.
- Módulo novo `:engine:piper`, com `PiperSpeechEngine`, catálogo, instalador, armazenamento e saída de áudio. Ele implementa o mesmo `SpeechEngine`/`ConfirmedUtterance` do ADR 0003.

### Seleção e contingência
- `SpeechRouter` (`:app`) escolhe o motor a cada pedido. O Piper só é usado quando é o preferido **e** está pronto; caso contrário, vai para o Android TTS.
- Se o Piper falhar **antes** do primeiro áudio, o mesmo pedido (mesmo ID) é refeito no Android TTS. Se a falha vier depois de o áudio começar, ela é repassada ao app, para nunca falar em dobro.
- Parar interrompe os dois motores. Nenhuma fala acontece sem `ConfirmedUtterance`.
- Preferências: `synthesizer` (padrão `ANDROID`), `piperVoiceId` e dois parâmetros reais do VITS (`noise_scale` = variação de entonação e `noise_w` = variação de ritmo, de 0 a 1). Esses parâmetros **não** são emoções. SSML não é suportado.
- Pressão de memória: o modelo é liberado (`Released`) e volta a ser carregado no próximo pedido. Enquanto isso, a fala vai pelo Android TTS.

### Pacotes de voz
- Os modelos **não** vão no APK. A voz é instalada a partir de um ZIP escolhido pelo usuário no seletor do sistema (SAF), sem permissão de armazenamento e sem INTERNET.
- Autenticação: o catálogo compilado no app (`VoiceCatalogData.kt`, gerado por `scripts/voice_packages.py --catalog`) fixa o SHA-256 de cada arquivo e o hash da árvore `espeak-ng-data`. O manifesto `capixalma-voice.json` que vem dentro do ZIP só identifica a voz; o app não confia nele.
- O instalador rejeita entradas com `..`, caminhos absolutos, arquivos fora do catálogo e tamanho acima do esperado. Ele não executa nada do pacote, extrai para um diretório temporário e só o promove depois de verificar tudo.
- `scripts/voice_packages.py` baixa os tarballs oficiais de `k2-fsa/sherpa-onnx` (release `tts-models`), confere o SHA-256 fixado e gera ZIPs determinísticos. Em 2026-12-04, os 6 ZIPs regenerados tiveram exatamente os `packageSha256` do catálogo.

### Saída de áudio
`AudioTrack` em modo stream, PCM float, com buffer de cerca de 0,5 s.
- O limite de início foi reduzido para 20 ms (`setStartThresholdInFrames`). Com o padrão, o fluxo só começava a tocar com o buffer cheio, e falas mais curtas que ele ("Sim", "Não") ficavam presas em silêncio, sem nunca terminar. O defeito foi observado no SM-P619 e a correção, verificada ali: 5 de 5 toques em Sim/Não concluídos, com 1º áudio entre 98 e 359 ms.
- O `drain` também desiste se a reprodução ficar parada por 1 s, para que nenhuma fala fique presa.

## Licenças
| Componente | Licença | Observação |
|---|---|---|
| sherpa-onnx (AAR) | Apache-2.0 | Compatível com GPL-3.0 |
| ONNX Runtime (ligado estaticamente no AAR) | MIT | — |
| espeak-ng-data (no pacote de voz, não no APK) | GPL-3.0-or-later | Mesma família de licença do app |
| Cadu, Jeff | CC0-1.0 | Dataset OHF-Voice/voice-datasets; base rdh |
| Faber | CC0-1.0 e CC-BY-4.0 | Base treinada com Hi-Fi TTS (SLR109): **exige atribuição**, que aparece na tela de vozes |
| Edresson | CC-BY-NC-SA | **Excluída**: o termo não comercial é incompatível com a redistribuição sob GPL |

A versão exata do ONNX Runtime embutido não foi conferida. Antes de distribuir, essa versão precisa entrar no inventário SPDX/SBOM (AGENTS.md).

## Medições no SM-P619 (2026-12-04)
Condições: Android 14, modo avião ligado, build **debug** (as bibliotecas nativas vêm pré-compiladas em release; a parte Kotlin não tem R8), 2 threads. O teste usado é `VoiceBenchmarkTest` (instrumentado, fora do CI), com 12 frases e mais uma repetição de controle. "1º áudio" é o tempo até o primeiro trecho de áudio gerado. São medições, não metas.

| Voz | Carga | 1º áudio mediana (máx.) | RTF mediana | PSS carregado / pico |
|---|---|---|---|---|
| Faber FP32 | 2,0 s | 215 ms (650) | 0,18 | 172 / 259 MB |
| Cadu FP32 | 1,3 s | 332 ms (2.384) | 0,27 | 170 / 279 MB |
| Jeff FP32 | 1,3 s | 348 ms (783) | 0,27 | 170 / 268 MB |
| Faber INT8 | 3,1 s | 532 ms (1.494) | 0,45 | 128 / 219 MB |
| Jeff INT8 | 1,8 s | 858 ms (1.758) | 0,64 | 126 / 218 MB |
| Cadu INT8 | 2,0 s | 867 ms (4.110) | 0,71 | 125 / 224 MB |

- Neste SoC, **FP32 é mais rápido que INT8**, ao custo de cerca de 45 MB a mais de PSS e de um pacote 3× maior (67 MB contra 22 MB).
- O máximo de cada voz corresponde à primeira frase depois da carga (aquecimento).
- Threads (Cadu INT8, frase longa): 1 thread = 814 ms; 2 = 867 ms (mediana do conjunto); 4 = 773 ms. Diferença pequena; o padrão continua 2.
- Instalação: 1,8–2,2 s (INT8) e 4,5–4,6 s (FP32). O pacote adulterado foi rejeitado.
- Android TTS (Samsung `pt-BR-SMTf00`): `onStart` em mediana de 9 ms em `synthesizeToFile`. Esse número **não** é comparável ao "1º áudio" do Piper, porque mede o início da síntese e não a entrega de áudio.
- A abertura a frio da build debug com o runtime incluído levou 2.159 ms (1 amostra), sem erros no logcat. Na Sprint 001, sem Piper, foram 1.945–2.312 ms em debug.

## Pendências
- **Avaliação auditiva humana:** os WAVs comparativos (Piper × Android TTS) foram gerados no aparelho, mas não houve escuta. Nenhuma afirmação sobre prosódia ou naturalidade é feita aqui.
- Medição em build `profile` (R8) e PSS do app completo com o Piper ativo durante o uso.
- Fluxo de instalação pelo SAF testado manualmente na interface. O benchmark instalou as vozes diretamente pelo instalador.
- Monkey ou sessão prolongada com o Piper como motor preferido.
- Escolha da voz padrão a recomendar (FP32 × INT8): depende da escuta e do orçamento de memória.
- Versão do ONNX Runtime e SBOM.
