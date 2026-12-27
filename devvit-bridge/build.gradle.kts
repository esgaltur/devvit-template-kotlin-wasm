import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

// devvit-bridge, Kotlin side: what a Kotlin/Wasm game in a Reddit web view needs to talk to its
// Devvit server and to devvit-loader.js. Knows nothing of the game; see README.md.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)

    // For tests, and for games that test their own code on the JVM.
    jvm()

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        nodejs()
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.serialization.json)
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        wasmJsMain.dependencies {
            implementation(libs.kotlinx.browser)
        }
    }
}
