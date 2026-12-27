package game

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BallTest {
    private fun Ball.after(seconds: Float): Ball = (1..(seconds * 60).toInt()).fold(this) { ball, _ -> ball.step(1f / 60) }

    @Test
    fun comesToRestOnTheFloor() = assertEquals(Ball(0f, 0f), Ball().after(20f))

    @Test
    fun aKickLiftsIt() = assertTrue(Ball(0f, 0f).kicked().after(0.3f).height > 0.2f)

    @Test
    fun neverLeavesTheScreen() {
        var ball = Ball()
        repeat(1000) {
            if (it % 7 == 0) ball = ball.kicked()
            ball = ball.step(1f / 60)
            assertTrue(ball.height in 0f..1f)
        }
    }
}
