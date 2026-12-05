# O código nativo do sherpa-onnx lê campos e chama métodos das classes Kotlin por nome
# (JNI GetFieldID/GetMethodID). Renomear ou remover quebra a síntese em release.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Callback chamado pelo JNI via GetMethodID("invoke", "([F)Ljava/lang/Integer;").
-keep class br.com.capixalma.engine.piper.ChunkCallback { *; }
