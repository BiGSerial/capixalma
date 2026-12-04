// AGP 9 tem suporte Kotlin embutido: não aplicar org.jetbrains.kotlin.android.
// Declarar o plugin Compose aqui alinha a versão do KGP à do catálogo.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
