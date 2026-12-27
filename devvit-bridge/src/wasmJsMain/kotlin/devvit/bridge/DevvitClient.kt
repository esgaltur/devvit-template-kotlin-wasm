@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package devvit.bridge

import kotlinx.coroutines.await
import kotlin.js.Promise

/**
 * Reddit's features for the web view (`@devvit/web/client`), for Kotlin: toasts, forms, navigation,
 * the expanded view, sharing, logging in, payments. They go through `devvit-client.js`, which bundles
 * Reddit's own library, so they behave exactly as Reddit's TypeScript; load that script before the game.
 * Outside a Reddit post, or without the script, each throws [DevvitUnavailableException]; check
 * [isAvailable] first. Realtime is [DevvitRealtime].
 */
object DevvitClient {
    /** True inside a Reddit post with `devvit-client.js` loaded. */
    val isAvailable: Boolean get() = DevvitWebView.isAvailable && hasClient()

    /** A short message at the bottom of Reddit's screen. */
    fun showToast(text: String, appearance: ToastAppearance = ToastAppearance.Neutral) {
        call("showToast", DevvitEffects.toast(text, appearance))
    }

    /** Opens a URL or a Reddit page, such as `https://www.reddit.com/r/games`. Reddit may ask the player first. */
    fun navigateTo(url: String) {
        call("navigateTo", url)
    }

    /** Opens the post [postId] (`t3_...`), large if [expanded], with [userData] for the game there (see [DevvitContext]). */
    fun navigateToPost(postId: String, expanded: Boolean = false, title: String? = null, path: String? = null, userData: String? = null) {
        call("navigateToPost", postId, DevvitEffects.postOptions(expanded, title, path, userData))
    }

    /** How Reddit shows the web view now; null outside Reddit. */
    val webViewMode: WebViewMode? get() = if (isAvailable) DevvitEffects.webViewMode(text("webViewMode")) else null

    /**
     * Shows the [entry] of `devvit.json` (`post.entrypoints`) large over the post. Reddit allows it only in
     * answer to a click or tap of the player: call it from `onClick`. Fails when there was none within a second.
     */
    suspend fun requestExpandedMode(entry: String, title: String? = null) {
        promise("requestExpandedMode", entry, DevvitEffects.viewOptions(title)).await<JsString?>()
    }

    /** Back from the large view into the post; only in answer to a click or tap, like [requestExpandedMode]. */
    suspend fun exitExpandedMode() {
        promise("exitExpandedMode").await<JsString?>()
    }

    /**
     * The phone's share sheet, or a copied link on a computer, for the current post or [postId]. [data]
     * (at most 1024 characters) reaches the game of whoever opens the link, as [shareData].
     */
    suspend fun showShareSheet(data: String? = null, title: String? = null, text: String? = null, postId: String? = null) {
        promise("showShareSheet", DevvitEffects.shareSheet(data, title, text, postId)).await<JsString?>()
    }

    /** The data of the share link this post was opened with; null without one. */
    val shareData: String? get() = if (isAvailable) text("shareData") else null

    /** Reddit's prompt to log in or sign up. */
    fun showLoginPrompt() {
        call("showLoginPrompt")
    }

    /** Shows [form] over the post and waits until the player sends or cancels it. */
    suspend fun showForm(form: DevvitForm): DevvitFormResult =
        DevvitFormResult.parse(promise("showForm", DevvitEffects.form(form)).await<JsString?>().toString())

    /** Whether the player allowed everything `devvit.json` asks to do in their name; only in answer to a click or tap. */
    suspend fun canRunAsUser(): Boolean = promise("canRunAsUser").await<JsString?>().toString() == "true"

    /** Reddit's payment flow for [skus] (from `products.json`); the server must check [DevvitOrder.orderId]. */
    suspend fun purchase(skus: List<String>, metadata: Map<String, String> = emptyMap()): DevvitOrder =
        DevvitOrder.parse(promise("purchase", DevvitEffects.order(skus, metadata)).await<JsString?>().toString())

    internal fun requireClient() {
        if (!DevvitWebView.isAvailable) throw DevvitUnavailableException("Reddit's features exist only inside a Reddit post")
        if (!hasClient()) throw DevvitUnavailableException("devvit-client.js is not loaded; load it before the game")
    }

    private fun call(name: String, vararg arguments: String) {
        requireClient()
        when (arguments.size) {
            0 -> call0(name)
            1 -> call1(name, arguments[0])
            else -> call2(name, arguments[0], arguments[1])
        }
    }

    private fun text(name: String): String? {
        requireClient()
        return text0(name)
    }

    private fun promise(name: String, vararg arguments: String): Promise<JsString?> {
        requireClient()
        return when (arguments.size) {
            0 -> promise0(name)
            1 -> promise1(name, arguments[0])
            else -> promise2(name, arguments[0], arguments[1])
        }
    }
}

private fun hasClient(): Boolean = js("typeof globalThis.devvitClient === 'object' && globalThis.devvitClient !== null")

private fun call0(name: String): Unit = js("{ globalThis.devvitClient[name](); }")

private fun call1(name: String, a: String): Unit = js("{ globalThis.devvitClient[name](a); }")

private fun call2(name: String, a: String, b: String): Unit = js("{ globalThis.devvitClient[name](a, b); }")

private fun text0(name: String): String? = js("((value) => typeof value === 'string' ? value : null)(globalThis.devvitClient[name]())")

/** Always a promise of a text, also when the function throws at once. */
private fun promise0(name: String): Promise<JsString?> =
    js("new Promise((resolve) => resolve(globalThis.devvitClient[name]())).then((value) => value == null ? null : String(value))")

private fun promise1(name: String, a: String): Promise<JsString?> =
    js("new Promise((resolve) => resolve(globalThis.devvitClient[name](a))).then((value) => value == null ? null : String(value))")

private fun promise2(name: String, a: String, b: String): Promise<JsString?> =
    js("new Promise((resolve) => resolve(globalThis.devvitClient[name](a, b))).then((value) => value == null ? null : String(value))")
