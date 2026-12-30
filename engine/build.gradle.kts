import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // Plain Kotlin, no Android. The plugin is already on the build classpath, so it takes no version here.
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        // Stops code from using Java methods newer than 17, which Android may not have.
        freeCompilerArgs.add("-Xjdk-release=17")
    }
}

// The Kotlin plugin also adds a compiler for .kts script files. This module has none, so skip it.
configurations.configureEach {
    if (name.startsWith("kotlinCompilerPluginClasspath")) {
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-scripting-compiler-embeddable")
    }
}

dependencies {
    testImplementation(libs.junit)
}
