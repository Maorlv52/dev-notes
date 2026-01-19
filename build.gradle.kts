plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.1.20"
    id("org.jetbrains.intellij.platform") version "2.10.2"
}

group = "com.example"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        // Target WebStorm
        webstorm("2024.3")

        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)

        // No additional plugin dependencies - uses built-in Scratches feature
    }
}

intellijPlatform {
    pluginConfiguration {
        name = "Dev Notes"

        ideaVersion {
            sinceBuild = "243"
            untilBuild = "253.*"
        }

        changeNotes = """
            Initial version - Global Dev Notes tool window for managing personal text and markdown notes.
        """.trimIndent()
    }
}

tasks {
    withType<JavaCompile> {
        sourceCompatibility = "21"
        targetCompatibility = "21"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

// Disable instrumentation to avoid network issues with JetBrains repositories
tasks.named("instrumentCode") {
    enabled = false
}

tasks.named("instrumentTestCode") {
    enabled = false
}
