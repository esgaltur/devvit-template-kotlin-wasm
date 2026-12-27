package devvit.bridge

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The arguments of Reddit's client functions, in the shapes of `@devvit/web/client`. */
class DevvitEffectsTest {
    @Test
    fun toastsAndViews() {
        assertEquals("""{"text":"Saved","appearance":"success"}""", DevvitEffects.toast("Saved", ToastAppearance.Success))
        assertEquals("""{"text":"Hi","appearance":"neutral"}""", DevvitEffects.toast("Hi", ToastAppearance.Neutral))
        assertEquals("""{"title":"Level 3"}""", DevvitEffects.viewOptions("Level 3"))
        assertEquals("{}", DevvitEffects.viewOptions(null))
        assertEquals("""{"presentation":"expanded","userData":"L03"}""", DevvitEffects.postOptions(true, null, null, "L03"))
        assertEquals("{}", DevvitEffects.postOptions(false, null, null, null))
        assertEquals(WebViewMode.Expanded, DevvitEffects.webViewMode("expanded"))
        assertEquals(WebViewMode.Inline, DevvitEffects.webViewMode("inline"))
        assertEquals(null, DevvitEffects.webViewMode("sideways"))
    }

    @Test
    fun sharingTakesAtMost1024Characters() {
        assertEquals("""{"data":"L03","text":"Beat this"}""", DevvitEffects.shareSheet("L03", null, "Beat this", null))
        DevvitEffects.shareSheet("x".repeat(1024), null, null, null)
        assertFailsWith<IllegalArgumentException> { DevvitEffects.shareSheet("x".repeat(1025), null, null, null) }
    }

    @Test
    fun ordersAndTheirResults() {
        assertEquals("""{"skus":["hint"]}""", DevvitEffects.order(listOf("hint"), emptyMap()))
        assertEquals("""{"skus":["a","b"],"metadata":{"level":"L03"}}""", DevvitEffects.order(listOf("a", "b"), mapOf("level" to "L03")))
        assertFailsWith<IllegalArgumentException> { DevvitEffects.order(emptyList(), emptyMap()) }

        assertEquals(DevvitOrder(DevvitOrder.Status.Success, orderId = "o1"), DevvitOrder.parse("""{"status":1,"orderId":"o1","order":{"skus":["a"]}}"""))
        assertEquals(DevvitOrder(DevvitOrder.Status.Cancelled), DevvitOrder.parse("""{"status":0}"""))
        assertEquals(
            DevvitOrder(DevvitOrder.Status.Error, errorMessage = "Card declined", errorCode = 7),
            DevvitOrder.parse("""{"status":2,"errorMessage":"Card declined","errorCode":7}"""),
        )
        assertEquals(DevvitOrder.Status.Error, DevvitOrder.parse("""{"status":-1}""").status)
    }
}
