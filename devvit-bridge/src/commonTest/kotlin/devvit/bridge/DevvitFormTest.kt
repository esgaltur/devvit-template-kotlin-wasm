package devvit.bridge

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlin.test.Test
import kotlin.test.assertEquals

/** Forms in the shape of Reddit's `Form` type (`@devvit/shared-types/shared/form.d.ts`). */
class DevvitFormTest {
    @Test
    fun aFormHasTheShapeOfRedditsType() {
        val form = DevvitForm(
            title = "Name your machine",
            acceptLabel = "Save",
            fields = listOf(
                DevvitFormField.Text("name", "Name", required = true, placeholder = "Big Wheel"),
                DevvitFormField.Number("speed", "Speed", defaultValue = 2.5),
                DevvitFormField.Toggle("public", "Show it to others", defaultValue = false),
                DevvitFormField.Select(
                    "parts",
                    "Parts",
                    options = listOf(DevvitFormField.Select.Option("Ramp", "ramp"), DevvitFormField.Select.Option("Fan", "fan")),
                    multiSelect = true,
                ),
                DevvitFormField.Group("More", listOf(DevvitFormField.Paragraph("notes", "Notes"), DevvitFormField.Image("photo", "Photo"))),
            ),
        )
        assertEquals(
            """{"fields":[{"type":"string","name":"name","label":"Name","required":true,"placeholder":"Big Wheel"},""" +
                """{"type":"number","name":"speed","label":"Speed","defaultValue":2.5},""" +
                """{"type":"boolean","name":"public","label":"Show it to others","defaultValue":false},""" +
                """{"type":"select","name":"parts","label":"Parts","options":[{"label":"Ramp","value":"ramp"},{"label":"Fan","value":"fan"}],"multiSelect":true},""" +
                """{"type":"group","label":"More","fields":[{"type":"paragraph","name":"notes","label":"Notes"},{"type":"image","name":"photo","label":"Photo"}]}],""" +
                """"title":"Name your machine","acceptLabel":"Save"}""",
            DevvitEffects.form(form),
        )
    }

    @Test
    fun theAnswerGivesTheValuesByName() {
        val sent = DevvitFormResult.parse(
            """{"action":"SUBMITTED","values":{"name":"Wheel","speed":3,"public":true,"parts":["ramp","fan"]}}""",
        )
        val values = buildJsonObject {
            put("name", JsonPrimitive("Wheel"))
            put("speed", JsonPrimitive(3))
            put("public", JsonPrimitive(true))
            put("parts", buildJsonArray { add("ramp"); add("fan") })
        }
        assertEquals(DevvitFormResult.Submitted(values), sent)
        sent as DevvitFormResult.Submitted
        assertEquals("Wheel", sent.text("name"))
        assertEquals(3.0, sent.number("speed"))
        assertEquals(true, sent.toggle("public"))
        assertEquals(listOf("ramp", "fan"), sent.choices("parts"))
        assertEquals(null, sent.text("speed"), "a number is no text")
        assertEquals(emptyList(), sent.choices("missing"))

        assertEquals(DevvitFormResult.Canceled, DevvitFormResult.parse("""{"action":"CANCELED"}"""))
        assertEquals(DevvitFormResult.Submitted(JsonObject(emptyMap())), DevvitFormResult.parse("""{"action":"SUBMITTED"}"""))
    }
}
