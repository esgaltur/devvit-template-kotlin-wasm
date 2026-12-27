package game

import kotlin.math.abs

/** A ball that falls and bounces. Heights are parts of the screen: 0 is the floor, 1 the top. */
data class Ball(val height: Float = 0.5f, val speed: Float = 0f) {
    /** The ball [seconds] later. */
    fun step(seconds: Float): Ball {
        val newSpeed = speed - GRAVITY * seconds
        val newHeight = height + newSpeed * seconds
        return when {
            newHeight > 1f -> Ball(1f, -abs(newSpeed) * BOUNCE)
            newHeight >= 0f -> Ball(newHeight, newSpeed)
            abs(newSpeed) < RESTING_SPEED -> Ball(0f, 0f)
            else -> Ball(0f, abs(newSpeed) * BOUNCE)
        }
    }

    fun kicked(): Ball = copy(speed = KICK)

    private companion object {
        const val GRAVITY = 1.8f
        const val KICK = 1.1f
        const val BOUNCE = 0.7f
        const val RESTING_SPEED = 0.08f
    }
}
