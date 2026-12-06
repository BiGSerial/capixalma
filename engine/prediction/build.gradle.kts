import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Motor de predição em Kotlin puro (sem Android): testável na JVM e reutilizável (ADR 0008).
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    explicitApi()
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    api(project(":core:domain"))

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

// Classpath da ponte de benchmark (ml/scripts): não faz parte do app nem do CI.
tasks.register("benchmarkClasspath") {
    description = "Escreve o classpath de LexicalStdioServer em build/bench-classpath.txt"
    dependsOn("testClasses")
    val output = layout.buildDirectory.file("bench-classpath.txt")
    val classpath = sourceSets["test"].runtimeClasspath
    outputs.file(output)
    doLast { output.get().asFile.writeText(classpath.asPath) }
}
