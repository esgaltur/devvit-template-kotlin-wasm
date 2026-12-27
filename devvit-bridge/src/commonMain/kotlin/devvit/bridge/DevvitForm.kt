package devvit.bridge

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A form that Reddit shows over the post (`showForm` of `@devvit/web/client`), in the shape of
 * Reddit's `Form` type. Show it with `DevvitClient.showForm`.
 */
@Serializable
data class DevvitForm(
    val fields: List<DevvitFormField>,
    val title: String? = null,
    val description: String? = null,
    val acceptLabel: String? = null,
    val cancelLabel: String? = null,
)

/** One field of a [DevvitForm]. Its value comes back under [name]. */
@Serializable
sealed interface DevvitFormField {
    /** One line of text. */
    @Serializable
    @SerialName("string")
    data class Text(
        val name: String,
        val label: String,
        val helpText: String? = null,
        val required: Boolean? = null,
        val disabled: Boolean? = null,
        val defaultValue: String? = null,
        val placeholder: String? = null,
        /** Shown as dots, like a password. */
        val isSecret: Boolean? = null,
    ) : DevvitFormField

    /** Several lines of text. */
    @Serializable
    @SerialName("paragraph")
    data class Paragraph(
        val name: String,
        val label: String,
        val helpText: String? = null,
        val required: Boolean? = null,
        val disabled: Boolean? = null,
        val defaultValue: String? = null,
        val placeholder: String? = null,
        val lineHeight: Int? = null,
    ) : DevvitFormField

    @Serializable
    @SerialName("number")
    data class Number(
        val name: String,
        val label: String,
        val helpText: String? = null,
        val required: Boolean? = null,
        val disabled: Boolean? = null,
        val defaultValue: Double? = null,
    ) : DevvitFormField

    /** A switch; its value is always there. */
    @Serializable
    @SerialName("boolean")
    data class Toggle(
        val name: String,
        val label: String,
        val helpText: String? = null,
        val disabled: Boolean? = null,
        val defaultValue: Boolean? = null,
    ) : DevvitFormField

    /** A choice among [options]; its value is the list of chosen [Option.value]s. */
    @Serializable
    @SerialName("select")
    data class Select(
        val name: String,
        val label: String,
        val options: List<Option>,
        val helpText: String? = null,
        val required: Boolean? = null,
        val disabled: Boolean? = null,
        val defaultValue: List<String>? = null,
        val multiSelect: Boolean? = null,
    ) : DevvitFormField {
        @Serializable
        data class Option(val label: String, val value: String)
    }

    /** An image the player uploads; its value is the image's address on Reddit. */
    @Serializable
    @SerialName("image")
    data class Image(
        val name: String,
        val label: String,
        val helpText: String? = null,
        val required: Boolean? = null,
        val disabled: Boolean? = null,
    ) : DevvitFormField

    /** Fields shown together; their values come back as if they were not grouped. */
    @Serializable
    @SerialName("group")
    data class Group(
        val label: String,
        val fields: List<DevvitFormField>,
        val helpText: String? = null,
    ) : DevvitFormField
}

/** What the player did with a [DevvitForm]. */
sealed interface DevvitFormResult {
    data object Canceled : DevvitFormResult

    /** The values by field name, as Reddit sends them; read them with [text], [number], [toggle] and [choices]. */
    data class Submitted(val values: JsonObject) : DevvitFormResult {
        fun text(name: String): String? = primitive(name)?.takeIf { it.isString }?.content

        fun number(name: String): Double? = primitive(name)?.doubleOrNull

        fun toggle(name: String): Boolean? = primitive(name)?.booleanOrNull

        fun choices(name: String): List<String> =
            (values[name] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()

        private fun primitive(name: String): JsonPrimitive? = values[name] as? JsonPrimitive
    }

    companion object {
        /** Reads Reddit's `{ action: 'SUBMITTED', values }` or `{ action: 'CANCELED' }`. */
        fun parse(json: String): DevvitFormResult {
            val reply = DevvitEnvelope.json.parseToJsonElement(json).jsonObject
            return when (reply["action"]?.jsonPrimitive?.content) {
                "SUBMITTED" -> Submitted(reply["values"] as? JsonObject ?: JsonObject(emptyMap()))
                else -> Canceled
            }
        }
    }
}
