package game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import devvit.bridge.DevvitApi
import devvit.bridge.DevvitReply
import devvit.bridge.DevvitTransport
import devvit.bridge.call
import kotlinx.serialization.Serializable

/** The messages between the game and src/server/routes.ts. Change both together. */
@Serializable
data class Taps(val total: Int)

@Serializable
data class AddTaps(val count: Int)

/**
 * Taps of everyone in this post. Shows a tap at once and sends it with the next [sync].
 * Without a [transport], such as on the desktop, it only counts here.
 */
class TapCounter(private val transport: DevvitTransport?) {
    private var saved by mutableIntStateOf(0)
    private var unsent by mutableIntStateOf(0)

    val total: Int get() = saved + unsent

    /** A text for the player when the last [sync] did not work. */
    var problem: String? by mutableStateOf(null)
        private set

    fun tap() {
        unsent++
    }

    /** Asks for the total. A question may be repeated, so the bridge tries three times. */
    suspend fun load() {
        if (transport != null) take(DevvitApi(transport).call<Taps>("taps"))
    }

    /** Sends the taps since the last time. */
    suspend fun sync() {
        val count = unsent.coerceAtMost(MAX_PER_REQUEST)
        if (transport == null || count == 0) return
        // One attempt only: if just the answer was lost, sending again would count the taps twice.
        val reply = DevvitApi(transport, attempts = 1).call<AddTaps, Taps>("add-taps", AddTaps(count))
        // Without an answer nobody knows whether they were counted; an error says they were not.
        if (reply !is DevvitReply.Error) unsent -= count
        take(reply)
    }

    private fun take(reply: DevvitReply<Taps>?) {
        problem = when (reply) {
            is DevvitReply.Ok -> null.also { saved = reply.data.total }
            is DevvitReply.Error -> reply.message
            null -> "Reddit does not answer."
        }
    }

    companion object {
        /** The server refuses more. */
        const val MAX_PER_REQUEST = 50
    }
}
