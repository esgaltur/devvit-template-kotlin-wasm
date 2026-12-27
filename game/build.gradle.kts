import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    jvmToolchain(21)

    // For development only: `npm run desktop` opens the game in a window within seconds.
    jvm("desktop")

    // What runs on Reddit.
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("game")
        browser {
            commonWebpackConfig {
                outputFileName = "game.js" // Named in index.html too.
            }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":devvit-bridge"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("desktopMain").dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }
        wasmJsMain {
            // The page's start-up script, next to index.html.
            resources.srcDir(rootProject.layout.projectDirectory.dir("devvit-bridge/web"))
            dependencies {
                implementation(libs.kotlinx.browser)
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "game.MainKt"
    }
}

// Reddit serves the web view from webroot/ (devvit.json: post.dir). The splash page and
// devvit-client.js are added by scripts/build.mjs, so they must survive this.
fun Sync.intoWebroot() {
    group = "distribution"
    into(rootProject.layout.projectDirectory.dir("webroot"))
    exclude("*.ts", "tsconfig.json", "webpack.config.js", "**/*.map")
    preserve { include("splash.*", "devvit-client.js") }
}

tasks.register<Sync>("webroot") {
    description = "Copies the game, built for release, into webroot/."
    from(tasks.named("wasmJsBrowserDistribution"))
    intoWebroot()
}

tasks.register<Sync>("webrootDevelopment") {
    description = "Copies the game, built quickly, into webroot/."
    // Not from wasmJsBrowserDevelopmentExecutableDistribution: with Kotlin 2.5.0 that calls itself
    // up to date after a change, and the old game stays.
    from(tasks.named("wasmJsBrowserDevelopmentWebpack"))
    from(tasks.named("wasmJsProcessResources"))
    intoWebroot()
}
