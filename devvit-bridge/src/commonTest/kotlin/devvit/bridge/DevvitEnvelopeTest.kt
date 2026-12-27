package devvit.bridge

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DevvitEnvelopeTest {
    @Serializable
    private data class Score(val name: String, val stars: Int = 0)

    private fun reply(text: String?, request: String = "score") = DevvitEnvelope.reply(request, text, Score.serializer())

    @Test
    fun requestsHaveTheShapeTheServerReads() {
        assertEquals("/api/score", DevvitEnvelope.path("score"))
        assertEquals("""{"type":"score"}""", DevvitEnvelope.request("score"))
        assertEquals(
            """{"type":"score","data":{"level":"L01"}}""",
            DevvitEnvelope.request("score", buildJsonObject { put("level", JsonPrimitive("L01")) }),
        )
    }

    @Test
    fun aResponseCarriesItsDataAndMayHaveMoreThanTheGameKnows() {
        assertEquals(
            DevvitReply.Ok(Score("Ann", 3)),
            reply("""{"type":"score_response","data":{"name":"Ann","stars":3,"later":true},"other":1}"""),
        )
    }

    @Test
    fun anErrorSaysWhatHappenedAndWhetherToTryAgain() {
        assertEquals(
            DevvitReply.Error("Log in.", "signed_out", retryable = false),
            reply("""{"type":"score_error","code":"signed_out","retryable":false,"error":"Log in."}"""),
        )
        // Without a clear "no", nothing is given up.
        assertEquals(DevvitReply.Error("Hm"), reply("""{"type":"score_error","error":"Hm"}"""))
        assertEquals(DevvitReply.Error("Unknown error"), reply("""{"type":"score_error"}"""))
    }

    @Test
    fun aResponseWithoutUsableDataIsAnError() {
        assertEquals(DevvitReply.Error("Empty response"), reply("""{"type":"score_response"}"""))
        assertEquals(DevvitReply.Error("Empty response"), reply("""{"type":"score_response","data":null}"""))
        assertEquals(DevvitReply.Error("Malformed response"), reply("""{"type":"score_response","data":{"stars":3}}"""))
        assertEquals(DevvitReply.Error("Malformed response"), reply("""{"type":"score_response","data":"oops"}"""))
    }

    @Test
    fun anythingElseIsNoReply() {
        for (text in listOf(null, "", " ", "not json", "[]", "5", """{"hello":1}""", """{"type":"stateUpdate","data":{}}""")) {
            assertNull(reply(text), text)
        }
        // Not the reply to this request.
        assertNull(reply("""{"type":"init_response","data":{"name":"Ann"}}"""))
        assertNull(reply("""{"type":"score_response","data":{"name":"Ann"}}""", request = "sco"))
    }
}
