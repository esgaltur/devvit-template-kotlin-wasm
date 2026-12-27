package game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

private val Colors = darkColorScheme(primary = Color(0xFFB58CFF), background = Color(0xFF17122B), onBackground = Color(0xFFF3EEFF))
private val BallColors = listOf(Color(0xFFE9DBFF), Color(0xFF9A63FF), Color(0xFF4B1FA8))

/** The whole game: tap to keep the ball in the air. Replace it with yours. */
@Composable
fun App(counter: TapCounter, player: String?, onFirstScreen: () -> Unit = {}) {
    var ball by remember { mutableStateOf(Ball()) }
    fun kick() {
        ball = ball.kicked()
        counter.tap()
    }

    // The game loop: one step for each picture, however fast the display is.
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        onFirstScreen()
        while (true) withFrameNanos { now ->
            // After a pause, such as a hidden tab, the ball goes on where it was.
            ball = ball.step(((now - last) / 1e9f).coerceAtMost(0.05f))
            last = now
        }
    }
    // Talks to the server at most once a second, however fast somebody taps.
    LaunchedEffect(counter) {
        counter.load()
        while (true) {
            delay(1.seconds)
            counter.sync()
        }
    }

    MaterialTheme(Colors) {
        Surface(Modifier.fillMaxSize(), color = Colors.background) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures(onPress = { kick() }) }
                    .semantics { onClick("Kick the ball") { kick(); true } },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val radius = size.minDimension * 0.09f
                    val center = Offset(size.width / 2, radius + (size.height - 2 * radius) * (1 - ball.height))
                    drawCircle(Brush.radialGradient(BallColors, center - Offset(radius, radius) * 0.35f, radius * 1.5f), radius, center)
                }
                Column(
                    Modifier.align(Alignment.TopCenter).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(if (player == null) "Tap to keep the ball up" else "Tap to keep the ball up, $player")
                    Text("${counter.total}", style = MaterialTheme.typography.displayMedium, color = Colors.primary)
                    Text(counter.problem ?: "taps by everyone in this post", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
