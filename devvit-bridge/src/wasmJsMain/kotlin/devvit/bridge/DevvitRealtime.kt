@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package devvit.bridge

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonElement

/**
 * Reddit's realtime channels (`connectRealtime` of `@devvit/web/client`): messages that the app's server
 * sends with `realtime.send(channel, message)` of `@devvit/web/server`, to everybody in the channel.
 * Needs `devvit-client.js`, like [DevvitClient], and `"realtime": true` in the permissions of `devvit.json`.
 */
object DevvitRealtime {
    sealed interface Event {
        data object Connected : Event

        data class Message(val data: JsonElement) : Event

        /** The connection dropped; Reddit tries to connect again by itself. */
        data object Disconnected : Event
    }

    /**
     * What happens in [channel] while the flow is collected: it connects when collecting starts and
     * disconnects when it ends. Channel names may contain letters, digits and `_` only.
     */
    fun events(channel: String): Flow<Event> = callbackFlow {
        DevvitClient.requireClient()
        connect(
            channel,
            onMessage = { trySend(Event.Message(DevvitEnvelope.json.parseToJsonElement(it))) },
            onConnect = { trySend(Event.Connected) },
            onDisconnect = { trySend(Event.Disconnected) },
        )
        awaitClose { disconnect(channel) }
    }

    /** Only the messages of [channel]. */
    fun messages(channel: String): Flow<JsonElement> = events(channel).filterIsInstance<Event.Message>().map { it.data }

    fun isConnected(channel: String): Boolean = DevvitClient.isAvailable && connected(channel)
}

private fun connect(channel: String, onMessage: (String) -> Unit, onConnect: () -> Unit, onDisconnect: () -> Unit): Unit =
    js("{ globalThis.devvitClient.connectRealtime(channel, onMessage, onConnect, onDisconnect); }")

private fun disconnect(channel: String): Unit = js("{ globalThis.devvitClient.disconnectRealtime(channel); }")

private fun connected(channel: String): Boolean = js("globalThis.devvitClient.isRealtimeConnected(channel) === true")
