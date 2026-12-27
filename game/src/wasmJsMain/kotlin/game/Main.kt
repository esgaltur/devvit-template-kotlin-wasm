package game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeViewport
import devvit.bridge.DevvitContext
import devvit.bridge.DevvitLoader
import devvit.bridge.DevvitWebView
import kotlinx.browser.document

/** The game in a Reddit post, or in a plain browser tab, where there is no server. */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    DevvitLoader.step("running")
    val counter = TapCounter(if (DevvitWebView.isAvailable) DevvitWebView.transport else null)
    // An element of its own: Compose removes everything else from the one it gets.
    ComposeViewport(document.getElementById("game")!!) {
        LaunchedEffect(Unit) { DevvitLoader.step("drawing") }
        App(counter, player = DevvitContext.username, onFirstScreen = DevvitLoader::ready)

        // After an error devvit-loader.js asks for new pictures, to see whether drawing still works.
        var redraws by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) { DevvitLoader.onRedrawRequest { redraws++ } }
        Canvas(Modifier.size(1.dp).graphicsLayer()) { drawRect(Color.Transparent, alpha = redraws % 2f) }
    }
}
