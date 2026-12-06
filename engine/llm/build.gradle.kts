import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/*
 * Motor experimental de frases com modelo de linguagem local (llama.cpp, MIT), opcional.
 * Só entra no build com -Pcapixalma.llm=true (ver settings.gradle.kts) e exige o código do
 * llama.cpp em ml/vendor/llama.cpp (ml/device/build_llama_android.sh). O modelo NUNCA vai no
 * APK: é copiado para o aparelho à parte (ml/device/install_llm_model.sh).
 */
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "br.com.capixalma.engine.llm"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    ndkVersion = "30.0.16248370"

    defaultConfig {
        minSdk = 31
        consumerProguardFiles("consumer-rules.pro")
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild {
            cmake {
                // Sempre otimizado, mesmo no build debug do app: em Debug a inferência fica inviável.
                arguments += listOf(
                    "-DCMAKE_BUILD_TYPE=Release",
                    "-DLLAMA_DIR=${rootDir.resolve("ml/vendor/llama.cpp").absolutePath}",
                )
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.1.2"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        // Protótipo só para o SM-P619 (arm64 com dotprod); outras ABIs ficam sem a fonte opcional.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "ChromeOsAbiSupport")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    api(project(":core:domain"))
    implementation(project(":engine:prediction"))
}
