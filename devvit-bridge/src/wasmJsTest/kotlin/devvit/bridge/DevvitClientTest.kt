@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package devvit.bridge

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The calls from Kotlin into `devvit-client.js`, against a stand-in for it that notes every call.
 * `devvit-bridge/web/devvit-client.test.ts` tests that script against Reddit's real library.
 */
class DevvitClientTest {
    @AfterTest
    fun leaveReddit() = removeFakes()

    @Test
    fun outsideRedditOrWithoutTheScriptNothingIsAvailable() = runTest {
        assertFalse(DevvitClient.isAvailable)
        assertFailsWith<DevvitUnavailableException> { DevvitClient.showToast("Hi") }
        installDevvit()
        assertFalse(DevvitClient.isAvailable, "devvit-client.js is missing")
        assertFailsWith<DevvitUnavailableException> { DevvitClient.showLoginPrompt() }
        assertFailsWith<DevvitUnavailableException> { DevvitClient.showForm(DevvitForm(emptyList())) }
        assertNull(DevvitClient.webViewMode)
        assertFalse(DevvitRealtime.isConnected("game"))
    }

    @Test
    fun effectsAreHandedOnAsReddit() = runTest {
        installDevvit()
        installClient()
        assertTrue(DevvitClient.isAvailable)
        DevvitClient.showToast("Saved", ToastAppearance.Success)
        DevvitClient.navigateTo("https://www.reddit.com/r/games")
        DevvitClient.navigateToPost("t3_p", expanded = true)
        DevvitClient.requestExpandedMode("game", title = "Level 3")
        DevvitClient.exitExpandedMode()
        DevvitClient.showLoginPrompt()
        DevvitClient.showShareSheet(data = "L03")
        assertEquals(
            listOf(
                """showToast {"text":"Saved","appearance":"success"}""",
                "navigateTo https://www.reddit.com/r/games",
                """navigateToPost t3_p {"presentation":"expanded"}""",
                """requestExpandedMode game {"title":"Level 3"}""",
                "exitExpandedMode",
                "showLoginPrompt",
                """showShareSheet {"data":"L03"}""",
            ),
            calls(),
        )
        assertEquals(WebViewMode.Expanded, DevvitClient.webViewMode)
        assertEquals("from a friend", DevvitClient.shareData)
    }

    @Test
    fun answersComeBackAsKotlin() = runTest {
        installDevvit()
        installClient()
        val form = DevvitForm(listOf(DevvitFormField.Text("name", "Name")))
        assertEquals(
            DevvitFormResult.Submitted(buildJsonObject { put("name", JsonPrimitive("Wheel")) }),
            DevvitClient.showForm(form),
        )
        assertEquals(DevvitOrder(DevvitOrder.Status.Success, orderId = "o1"), DevvitClient.purchase(listOf("hint")))
        assertTrue(DevvitClient.canRunAsUser())
        assertEquals(
            listOf("""showForm {"fields":[{"type":"string","name":"name","label":"Name"}]}""", """purchase {"skus":["hint"]}""", "canRunAsUser"),
            calls(),
        )
    }

    @Test
    fun aRefusalOfRedditReachesKotlin() = runTest {
        installDevvit()
        installClient()
        assertFailsWith<Throwable> { DevvitClient.showForm(DevvitForm(listOf(DevvitFormField.Text("refuse", "Refuse")))) }
    }

    @Test
    fun realtimeMessagesArriveWhileCollected() = runTest {
        installDevvit()
        installClient()
        val events = DevvitRealtime.events("game").take(4).toList()
        assertEquals(
            listOf(
                DevvitRealtime.Event.Connected,
                DevvitRealtime.Event.Message(buildJsonObject { put("x", JsonPrimitive(1)) }),
                DevvitRealtime.Event.Message(JsonPrimitive("hello")),
                DevvitRealtime.Event.Disconnected,
            ),
            events,
        )
        assertEquals(listOf("connectRealtime game", "disconnectRealtime game"), calls())
        assertTrue(DevvitRealtime.isConnected("game"))
    }

    @Test
    fun refusedStorageReadsNothingAndWritesNothing() {
        // Node.js has no localStorage, like a browser that refuses it.
        LocalStorage.write("key", "value")
        assertNull(LocalStorage.read("key"))
        LocalStorage.remove("key")
        val storage = DeviceStorage.forPlayer("game")
        storage.write("key", "value")
        assertEquals("value", storage.read("key"), "kept for the session")
    }
}

private fun installDevvit(): Unit =
    js("globalThis.devvit = { context: { subredditId: 't5_s', userId: 't2_u' }, webViewMode: 2, share: { userData: 'from a friend' } }")

/** Notes every call in `globalThis.calls`; answers as Reddit's library would. */
private fun installClient(): Unit = js(
    """{
    const calls = globalThis.calls = [];
    const note = (name) => (...args) => { calls.push([name, ...args.filter((a) => typeof a === 'string')].join(' ')); };
    globalThis.devvitClient = {
        showToast: note('showToast'), navigateTo: note('navigateTo'), navigateToPost: note('navigateToPost'),
        requestExpandedMode: note('requestExpandedMode'), exitExpandedMode: note('exitExpandedMode'),
        showLoginPrompt: note('showLoginPrompt'),
        showShareSheet: async (...args) => { note('showShareSheet')(...args); return ''; },
        webViewMode: () => 'expanded',
        shareData: () => globalThis.devvit.share.userData,
        showForm: async (form) => {
            note('showForm')(form);
            if (form.includes('refuse')) throw new Error('Invalid form');
            return JSON.stringify({ action: 'SUBMITTED', values: { name: 'Wheel' } });
        },
        purchase: async (order) => { note('purchase')(order); return JSON.stringify({ status: 1, orderId: 'o1' }); },
        canRunAsUser: async () => { note('canRunAsUser')(); return 'true'; },
        connectRealtime: (channel, onMessage, onConnect, onDisconnect) => {
            note('connectRealtime')(channel);
            onConnect();
            onMessage(JSON.stringify({ x: 1 }));
            onMessage(JSON.stringify('hello'));
            onDisconnect();
        },
        disconnectRealtime: note('disconnectRealtime'),
        isRealtimeConnected: (channel) => channel === 'game',
    };
    }""",
)

private fun callCount(): Int = js("globalThis.calls.length")

private fun call(index: Int): String = js("globalThis.calls[index]")

private fun calls(): List<String> = List(callCount()) { call(it) }

private fun removeFakes(): Unit = js("{ delete globalThis.devvit; delete globalThis.devvitClient; delete globalThis.calls; }")
