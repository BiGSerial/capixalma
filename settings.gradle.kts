pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Repositórios só no settings: módulos não podem declarar fontes extras.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        // sherpa-onnx (Apache-2.0) não publica em Maven Central: usa o AAR oficial do release
        // no GitHub. Repositório exclusivo para um único módulo; o SHA-256 é fixado em
        // gradle/verification-metadata.xml e confere com o digest publicado no release.
        exclusiveContent {
            forRepository {
                ivy("https://github.com/k2-fsa/sherpa-onnx/releases/download/") {
                    name = "sherpaOnnxReleases"
                    patternLayout { artifact("v[revision]/[module]-[revision].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeModule("com.k2fsa.sherpa.onnx", "sherpa-onnx-static-link-onnxruntime") }
        }
    }
}

rootProject.name = "capixalma"

include(":app")
include(":core:domain")
include(":core:data")
include(":engine:speech")
include(":engine:piper")
include(":engine:prediction")

// Motor experimental de frases com modelo local (llama.cpp): só com -Pcapixalma.llm=true e com o
// código em ml/vendor/llama.cpp. Fora disso (CI, builds normais) o módulo nem existe.
if (providers.gradleProperty("capixalma.llm").orNull == "true") {
    include(":engine:llm")
}
