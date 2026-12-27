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
        // The Kotlin half of the bridge is inside its npm package, so run `npm install` first.
        maven(rootDir.resolve("node_modules/devvit-kotlin-bridge/maven")) {
            content { includeGroup("io.github.esgaltur") }
        }
        google()
        mavenCentral()
    }
}

// Your game: Compose Multiplatform, compiled to WebAssembly for Reddit and to the JVM for quick local runs.
include(":game")
