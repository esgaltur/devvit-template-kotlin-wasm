rootProject.name = "kotlin-wasm-game"

pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

plugins {
    // Downloads the JDK that the build asks for when it is not installed.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    // Project-level repositories stay allowed: the Kotlin/Wasm plugin adds its own for Node.js.
    repositories {
        google()
        mavenCentral()
    }
}

// Your game: Compose Multiplatform, compiled to WebAssembly for Reddit and to the JVM for quick local runs.
include(":game")
// What any Kotlin/Wasm game needs inside a Reddit post, see devvit-bridge/README.md.
include(":devvit-bridge")
