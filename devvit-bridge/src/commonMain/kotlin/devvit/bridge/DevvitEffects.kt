package devvit.bridge

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Thrown by `DevvitClient` outside a Reddit post, or without `devvit-client.js` on the page. */
class DevvitUnavailableException(message: String) : IllegalStateException(message)

enum class ToastAppearance { Neutral, Success }

/** How Reddit shows the web view: in the feed or post (`Inline`), or large over it (`Expanded`). */
enum class WebViewMode { Inline, Expanded }

/** The result of `DevvitClient.purchase`: Reddit's `OrderResultEvent`. */
data class DevvitOrder(
    val status: Status,
    /** For the server to check the purchase with; set when it succeeded. */
    val orderId: String? = null,
    /** For the player, when it failed. */
    val errorMessage: String? = null,
    val errorCode: Int? = null,
) {
    enum class Status { Success, Cancelled, Error }

    companion object {
        /** Reads Reddit's `OrderResultEvent`, whose status is 0 cancelled, 1 success, 2 error. */
        fun parse(json: String): DevvitOrder {
            val order = DevvitEnvelope.json.parseToJsonElement(json).jsonObject
            val status = when (order["status"]?.jsonPrimitive?.intOrNull) {
                1 -> Status.Success
                0 -> Status.Cancelled
                else -> Status.Error
            }
            return DevvitOrder(
                status,
                orderId = order["orderId"]?.jsonPrimitive?.content,
                errorMessage = order["errorMessage"]?.jsonPrimitive?.content,
                errorCode = order["errorCode"]?.jsonPrimitive?.int,
            )
        }
    }
}

/**
 * The arguments of Reddit's client functions as JSON texts, in the shapes of `@devvit/web/client`.
 * `devvit-client.js` hands them on unchanged; kept here so they can be tested without a browser.
 */
object DevvitEffects {
    @Serializable
    private data class Toast(val text: String, val appearance: String)

    @Serializable
    private data class PostOptions(val presentation: String? = null, val title: String? = null, val path: String? = null, val userData: String? = null)

    @Serializable
    private data class ViewOptions(val title: String? = null)

    @Serializable
    private data class ShareSheet(val data: String? = null, val title: String? = null, val text: String? = null, val post: String? = null)

    @Serializable
    private data class Order(val skus: List<String>, val metadata: Map<String, String>? = null)

    private val json = DevvitEnvelope.json

    fun toast(text: String, appearance: ToastAppearance): String =
        json.encodeToString(Toast.serializer(), Toast(text, appearance.name.lowercase()))

    fun postOptions(expanded: Boolean, title: String?, path: String?, userData: String?): String =
        json.encodeToString(PostOptions.serializer(), PostOptions(if (expanded) "expanded" else null, title, path, userData))

    fun viewOptions(title: String?): String = json.encodeToString(ViewOptions.serializer(), ViewOptions(title))

    fun shareSheet(data: String?, title: String?, text: String?, postId: String?): String {
        require((data?.length ?: 0) <= MAX_SHARE_DATA) { "Reddit takes at most $MAX_SHARE_DATA characters of share data" }
        return json.encodeToString(ShareSheet.serializer(), ShareSheet(data, title, text, postId))
    }

    fun form(form: DevvitForm): String = json.encodeToString(DevvitForm.serializer(), form)

    fun order(skus: List<String>, metadata: Map<String, String>): String {
        require(skus.isNotEmpty()) { "At least one product" }
        return json.encodeToString(Order.serializer(), Order(skus, metadata.ifEmpty { null }))
    }

    fun webViewMode(name: String?): WebViewMode? = when (name) {
        "inline" -> WebViewMode.Inline
        "expanded" -> WebViewMode.Expanded
        else -> null
    }

    const val MAX_SHARE_DATA: Int = 1024
}
