import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "br.com.capixalma"
    // Compose 1.13 (BOM 2026.11.01) exige compilar contra a API 37.1.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        // Identificador provisório; confirmar antes de qualquer publicação (ADR 0001).
        applicationId = "br.com.capixalma"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        // Interface pt-BR: descarta traduções de bibliotecas não usadas (APK menor).
        localeFilters += listOf("pt-rBR")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Sem signingConfig: chaves nunca entram no repositório.
        }
        // Igual ao release (R8, sem depuração), assinado com a chave de debug local.
        // Só para medir desempenho real no aparelho; nunca distribuir.
        create("profile") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".profile"
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Não embutir o bloco de metadados de dependências cifrado para o Google Play.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // Runtime Piper (sherpa-onnx + onnxruntime) só para arm64-v8a (SM-P619 e maioria
            // dos aparelhos Android 12+). Nas outras ABIs o app segue com Android TTS.
            excludes += setOf(
                "lib/armeabi-v7a/libsherpa-onnx-jni.so",
                "lib/x86/libsherpa-onnx-jni.so",
                "lib/x86/libonnxruntime.so",
                "lib/x86_64/libsherpa-onnx-jni.so",
            )
            // Comprime as bibliotecas nativas no APK (download menor; extraídas na instalação).
            useLegacyPackaging = true
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        checkDependencies = true
        checkReleaseBuilds = true
        // Atualizações de versão são tratadas pelo Dependabot com revisão humana;
        // esses checks dependem de rede/estado externo e tornariam o lint não determinístico.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":engine:speech"))
    implementation(project(":engine:piper"))
    implementation(project(":engine:prediction"))
    // Protótipo de frases com modelo local: só em debug/profile e só com -Pcapixalma.llm=true.
    if (providers.gradleProperty("capixalma.llm").orNull == "true") {
        debugImplementation(project(":engine:llm"))
        "profileImplementation"(project(":engine:llm"))
    }
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4.accessibility)
    androidTestImplementation(libs.kotlin.test.junit)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
