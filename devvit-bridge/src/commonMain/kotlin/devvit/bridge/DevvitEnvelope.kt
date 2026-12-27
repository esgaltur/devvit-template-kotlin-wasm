package devvit.bridge

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** What the app's server answered to one request. */
sealed interface DevvitReply<out T> {
    /** The request worked; [data] is what the server sent back. */
    data class Ok<out T>(val data: T) : DevvitReply<T>

    /**
     * The server refused or failed: [message] is for the player, [code] for the game.
     * [retryable]: the same request may succeed later. Otherwise the answer is final.
     */
    data class Error(val message: String, val code: String = "", val retryable: Boolean = true) : DevvitReply<Nothing>
}

/**
 * The messages between a game in a Reddit web view and its Devvit server. The server's side is
 * `devvit-bridge/server/router.ts`; change both together.
 *
 * Game → server: POST `/api/<request>` with `{"type":"<request>","data":...}`.
 * Server → game: `{"type":"<request>_response","data":...}` or
 * `{"type":"<request>_error","code":"...","retryable":false,"error":"..."}`, both with HTTP 200.
 */
object DevvitEnvelope {
    /** Reads leniently and leaves out unset values, so either side can add fields without breaking the other. */
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    /** Where the server takes [request]. */
    fun path(request: String): String = "/api/$request"

    /** The body of [request], with [data] if it has any. */
    fun request(request: String, data: JsonElement? = null): String =
        json.encodeToString(Request.serializer(), Request(request, data))

    /**
     * The server's reply to [request], its data read by [reader] with [json]. Null when [text] is no
     * reply to [request]: nothing, something else, or the reply to another request.
     */
    fun <T : Any> reply(request: String, text: String?, reader: DeserializationStrategy<T>, json: Json = this.json): DevvitReply<T>? {
        if (text.isNullOrBlank()) return null
        val reply = decode { this.json.decodeFromString(Reply.serializer(), text) } ?: return null
        return when (reply.type) {
            request + ERROR -> DevvitReply.Error(reply.error ?: "Unknown error", reply.code, reply.retryable)
            request + RESPONSE -> {
                val data = reply.data ?: return DevvitReply.Error("Empty response")
                decode { json.decodeFromJsonElement(reader, data) }?.let { DevvitReply.Ok(it) } ?: DevvitReply.Error("Malformed response")
            }
            else -> null
        }
    }

    /** SerializationException is an IllegalArgumentException, and so are the checks of `init` blocks. */
    private inline fun <T : Any> decode(read: () -> T): T? = try {
        read()
    } catch (e: IllegalArgumentException) {
        null
    }

    private const val RESPONSE = "_response"
    private const val ERROR = "_error"

    @Serializable
    private data class Request(val type: String, val data: JsonElement? = null)

    @Serializable
    private data class Reply(
        val type: String,
        val data: JsonElement? = null,
        val error: String? = null,
        val code: String = "",
        /** An error that does not say so may pass, so nothing is given up because of it. */
        val retryable: Boolean = true,
    )
}
