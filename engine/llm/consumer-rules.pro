# Carregado por reflexão pelo app (AppContainer) e chamado do código nativo.
-keep class br.com.capixalma.engine.llm.LlmPrediction { public static *** create(...); }
-keepclasseswithmembernames class br.com.capixalma.engine.llm.NativeLlm { native <methods>; }
