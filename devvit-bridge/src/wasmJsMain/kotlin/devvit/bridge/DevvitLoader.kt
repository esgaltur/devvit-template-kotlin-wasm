@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package devvit.bridge

import kotlinx.browser.document

/**
 * The Kotlin half of `devvit-loader.js`, the page's script that loads the game, shows how far it is
 * and reports how the start went. Without that script these calls do nothing.
 */
object DevvitLoader {
    /** Marks a step of the start, such as `running`; the start report says when each one was reached. */
    fun step(name: String): Unit = dispatchStep(STEP, name)

    /** The game's first screen is drawn: the loading screen goes, and the start is reported. */
    fun ready(): Unit = dispatch(READY)

    /**
     * Writes a problem or a measurement of the game to the app's log, the same way the loader reports
     * starts: one report per [what] and page, with the device but not the player.
     */
    fun report(what: String, message: String): Unit = dispatchReport(REPORT, what, message)

    /**
     * One error while drawing can freeze the picture for good, while the game goes on and knows
     * nothing of it. So after an error the loader asks for a few new pictures and counts what reaches
     * the graphics chip; [redraw] must draw one, also on a screen at rest. Without it the loader says
     * after an error that the game has stopped.
     */
    fun onRedrawRequest(redraw: () -> Unit) {
        document.addEventListener(REDRAW, { redraw() })
    }

    private const val STEP = "game-step"
    private const val READY = "game-ready"
    private const val REDRAW = "game-redraw"
    private const val REPORT = "game-report"
}

private fun dispatchReport(type: String, what: String, message: String): Unit =
    js("document.dispatchEvent(new CustomEvent(type, { detail: { what: what, message: message } }))")

private fun dispatchStep(type: String, name: String): Unit = js("document.dispatchEvent(new CustomEvent(type, { detail: name }))")

private fun dispatch(type: String): Unit = js("document.dispatchEvent(new Event(type))")
