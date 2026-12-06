# ADR 0005 — Piper TTS offline
Status: autorizado para prova de conceito e integração condicionada à homologação na Sprint 001.

Manter Android TTS como contingência. Avaliar Piper (https://github.com/OHF-Voice/piper1-gpl) diretamente ou por runtime Android compatível, como sherpa-onnx (https://github.com/k2-fsa/sherpa-onnx). Verificar versões, ABI arm64-v8a, licenças do runtime e de cada modelo antes de redistribuir. Não presumir suporte a emoções ou SSML.

Reutilizar SpeechEngine e ConfirmedUtterance. Seleção de motor e voz configurável, cancelamento, identificador único por fala, inicialização assíncrona, fallback explícito, nenhuma fala automática. Modelos opcionais instaláveis via SAF, manifesto versionado, checksum e origem autenticada, sem INTERNET no núcleo. Não embarcar modelos no APK base. Não executar código arbitrário.

Avaliar modelos pt-BR disponíveis, incluindo cadu, edresson, faber e jeff se confirmados. Comparar com Android TTS usando frases idênticas declarativas, interrogativas, exclamativas, pausas e acentos. Medir latência até primeiro áudio, PSS, estabilidade, tamanho, consumo e funcionamento em modo avião no SM-P619. Testar repetição, interrupção, modelo inválido, ausência de voz e pressão de memória. Registrar avaliação auditiva humana; não declarar prosódia melhor sem evidência.

Se Piper não satisfizer requisitos de estabilidade, licença ou expressividade, manter Android TTS funcional e registrar bloqueio. Não iniciar clonagem de voz, LLM ou visão. Sem push, merge ou release pelo agente sem autorização; sem coautoria IA.
