package game

import androidx.compose.ui.window.singleWindowApplication

/** The game in a window, without Reddit: `npm run desktop`. */
fun main() {
    val counter = TapCounter(transport = null)
    singleWindowApplication(title = "Kotlin/Wasm game") { App(counter, player = null) }
}
