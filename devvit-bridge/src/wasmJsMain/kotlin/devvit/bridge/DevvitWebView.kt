@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package devvit.bridge

import kotlinx.coroutines.await
import kotlinx.serialization.json.JsonObject
import kotlin.js.Promise

/** The web view of a Reddit post, as Reddit's own script there prepares it (the `devvit` global). */
object DevvitWebView {
    /** True inside a Reddit post; false in a plain browser tab, where the game has to do without a server. */
    val isAvailable: Boolean get() = hasDevvitGlobal()

    /**
     * Requests to the app's own server. Reddit's script signs requests to the page's own origin, so
     * the server knows the post and the player (`context` of `@devvit/web/server`); the game sends neither.
     * Returns null when the request fails or the reply cannot be read.
     */
    val transport: DevvitTransport = DevvitTransport { path, body -> post(path, body).await<JsString?>()?.toString() }
}

/**
 * Where the web view runs, as Reddit says (`devvit.context`). Every value is null outside Reddit, and
 * also when Reddit does not say: no player when nobody is logged in, no post outside of one.
 */
object DevvitContext {
    val postId: String? get() = text("postId")
    val subredditId: String? get() = text("subredditId")
    val subredditName: String? get() = text("subredditName")

    /** The player's id (`t2_...`); null when nobody is logged in. */
    val userId: String? get() = text("userId")
    val username: String? get() = text("username")

    /** Version of the uploaded app that runs, e.g. `1.2.3`. */
    val appVersion: String? get() = text("appVersion")

    val appSlug: String? get() = text("appSlug")

    /** The comment the web view belongs to, if any (`t1_...`). */
    val commentId: String? get() = text("commentId")

    /** Who made the post (`t2_...`). */
    val postAuthorId: String? get() = text("postAuthorId")

    /** What the server stored with the post (`submitCustomPost({ postData })`), as JSON; null without. */
    val postData: JsonObject? get() = postDataJson()?.let { DevvitEnvelope.json.parseToJsonElement(it) as? JsonObject }

    /** `ANDROID` or `IOS` inside Reddit's app; null in a browser. */
    val nativeClient: String? get() = clientName()

    /** Version of Reddit's app, such as `2026.50.0.2417036`; null in a browser. */
    val nativeClientVersion: String? get() = clientVersion()

    /** Any other text in the context, by its name. */
    fun text(name: String): String? = contextText(name)
}

private fun post(path: String, body: String): Promise<JsString?> = js(
    """fetch(path, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: body })
        .then((response) => response.text())
        .catch(() => null)""",
)

private fun hasDevvitGlobal(): Boolean = js("typeof globalThis.devvit === 'object' && globalThis.devvit !== null")

private fun contextText(name: String): String? =
    js("typeof globalThis.devvit?.context?.[name] === 'string' ? globalThis.devvit.context[name] : null")

private fun postDataJson(): String? =
    js("globalThis.devvit?.context?.postData == null ? null : JSON.stringify(globalThis.devvit.context.postData)")

private fun clientVersion(): String? = js(
    "((v) => v == null ? null : [v.yyyy, v.release, v.attempt, v.number].join('.'))(globalThis.devvit?.context?.client?.version)",
)

private fun clientName(): String? =
    js("typeof globalThis.devvit?.context?.client?.name === 'string' ? globalThis.devvit.context.client.name : null")
