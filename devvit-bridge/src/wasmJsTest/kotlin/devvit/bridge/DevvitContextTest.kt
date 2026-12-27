@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package devvit.bridge

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DevvitContextTest {
    @AfterTest
    fun leaveReddit() = removeDevvit()

    @Test
    fun outsideRedditThereIsNothing() {
        removeDevvit()
        assertFalse(DevvitWebView.isAvailable)
        assertNull(DevvitContext.userId)
        assertNull(DevvitContext.nativeClient)
    }

    @Test
    fun insideRedditTheContextSaysWhereAndWho() {
        setDevvit(
            """{"context":{"postId":"t3_p","subredditId":"t5_s","subredditName":"games","userId":"t2_u","username":"ann",
               "appVersion":"1.2.3","client":{"name":"IOS","version":{"yyyy":2026,"release":50}},"commentId":7}}""",
        )
        assertTrue(DevvitWebView.isAvailable)
        assertEquals("t3_p", DevvitContext.postId)
        assertEquals("t5_s", DevvitContext.subredditId)
        assertEquals("games", DevvitContext.subredditName)
        assertEquals("t2_u", DevvitContext.userId)
        assertEquals("ann", DevvitContext.username)
        assertEquals("1.2.3", DevvitContext.appVersion)
        assertEquals("IOS", DevvitContext.nativeClient)
        // Only texts are taken.
        assertNull(DevvitContext.text("commentId"))
        assertNull(DevvitContext.text("missing"))
    }

    @Test
    fun aLoggedOutPlayerOnTheWebsiteHasNoIdAndNoApp() {
        setDevvit("""{"context":{"postId":"t3_p","subredditId":"t5_s"}}""")
        assertTrue(DevvitWebView.isAvailable)
        assertNull(DevvitContext.userId)
        assertNull(DevvitContext.nativeClient)
    }
}

private fun setDevvit(json: String): Unit = js("globalThis.devvit = JSON.parse(json)")

private fun removeDevvit(): Unit = js("delete globalThis.devvit")
