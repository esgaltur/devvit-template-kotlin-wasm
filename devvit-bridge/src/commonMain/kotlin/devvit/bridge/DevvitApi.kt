package devvit.bridge

import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.serializer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Posts [body] to [path] of the app's own server and returns the reply's text; null without one. */
fun interface DevvitTransport {
    suspend fun post(path: String, body: String): String?
}

/**
 * Requests to the app's Devvit server, in the messages of [DevvitEnvelope]. In a web view the
 * transport is `DevvitWebView.transport`; tests give a fake one.
 *
 * Connections inside Reddit's apps drop out now and then, so a request that gets no reply within
 * [timeout] is sent again, up to [attempts] times in all. A reply, also an error, is never repeated:
 * what it means is up to the caller.
 */
class DevvitApi(
    private val transport: DevvitTransport,
    private val json: Json = DevvitEnvelope.json,
    private val attempts: Int = 3,
    private val timeout: Duration = 10.seconds,
    /** Waited after the first silence, twice that after the second, and so on. */
    private val retryDelay: Duration = 500.milliseconds,
) {
    init {
        require(attempts >= 1) { "attempts must be at least 1" }
    }

    /** Sends [request] with [data] and reads the reply's data with [reader]; null when the server never answered. */
    suspend fun <T : Any> call(request: String, reader: DeserializationStrategy<T>, data: JsonElement? = null): DevvitReply<T>? {
        val body = DevvitEnvelope.request(request, data)
        repeat(attempts) { attempt ->
            val text = withTimeoutOrNull(timeout) { transport.post(DevvitEnvelope.path(request), body) }
            DevvitEnvelope.reply(request, text, reader, json)?.let { return it }
            if (attempt < attempts - 1) delay(retryDelay * (attempt + 1))
        }
        return null
    }

    /** Sends [request] with [data], written by [writer]. */
    suspend fun <Q, T : Any> call(request: String, reader: DeserializationStrategy<T>, data: Q, writer: SerializationStrategy<Q>): DevvitReply<T>? =
        call(request, reader, json.encodeToJsonElement(writer, data))
}

/** Sends [request] without data: `api.call<InitResponse>("init")`. */
suspend inline fun <reified T : Any> DevvitApi.call(request: String): DevvitReply<T>? = call(request, serializer<T>())

/** Sends [request] with [data]: `api.call<SaveRequest, SaveResponse>("save", request)`. */
suspend inline fun <reified Q, reified T : Any> DevvitApi.call(request: String, data: Q): DevvitReply<T>? =
    call(request, serializer<T>(), data, serializer<Q>())
