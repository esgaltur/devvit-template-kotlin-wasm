package devvit.bridge

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class DevvitApiTest {
    @Serializable
    private data class Save(val level: String)

    @Serializable
    private data class Saved(val stars: Int)

    /** Answers with [replies] in turn, null meaning no reply; afterwards always with the last one. */
    private class FakeServer(vararg replies: String?) : DevvitTransport {
        private val replies = replies.toList()
        val requests = mutableListOf<Pair<String, String>>()
        val times = mutableListOf<Long>()
        var clock: () -> Long = { 0 }

        override suspend fun post(path: String, body: String): String? {
            requests += path to body
            times += clock()
            return replies[minOf(requests.size, replies.size) - 1]
        }
    }

    @Test
    fun sendsTheRequestAndReadsTheReply() = runTest {
        val server = FakeServer("""{"type":"save_response","data":{"stars":2}}""")
        val reply = DevvitApi(server).call<Save, Saved>("save", Save("L01"))
        assertEquals(DevvitReply.Ok(Saved(2)), reply)
        assertEquals(listOf("/api/save" to """{"type":"save","data":{"level":"L01"}}"""), server.requests)
    }

    @Test
    fun silenceIsAskedAgainWithGrowingPauses() = runTest {
        val server = FakeServer(null, "nonsense", """{"type":"save_response","data":{"stars":1}}""")
        server.clock = { currentTime }
        assertEquals(DevvitReply.Ok(Saved(1)), DevvitApi(server).call<Saved>("save"))
        assertEquals(listOf(0L, 500L, 1500L), server.times)
    }

    @Test
    fun anErrorIsAnAnswerAndNotRepeated() = runTest {
        val server = FakeServer("""{"type":"save_error","code":"locked","retryable":false,"error":"Not yet."}""")
        assertEquals(DevvitReply.Error("Not yet.", "locked", retryable = false), DevvitApi(server).call<Saved>("save"))
        assertEquals(1, server.requests.size)
    }

    @Test
    fun theReplyToAnotherRequestCountsAsSilence() = runTest {
        val server = FakeServer("""{"type":"load_response","data":{"stars":3}}""")
        assertNull(DevvitApi(server, attempts = 2).call<Saved>("save"))
        assertEquals(2, server.requests.size)
    }

    @Test
    fun aServerThatNeverAnswersIsGivenUpAfterTheLastAttempt() = runTest {
        var calls = 0
        val api = DevvitApi(
            { _, _ ->
                calls++
                awaitCancellation()
            },
            attempts = 3,
            timeout = 10.seconds,
        )
        assertNull(api.call<Saved>("save"))
        assertEquals(3, calls)
        // Three waits of 10 s, and pauses of 0.5 and 1 s between them.
        assertEquals(31_500L, currentTime)
    }

    @Test
    fun atLeastOneAttempt() {
        assertFailsWith<IllegalArgumentException> { DevvitApi({ _, _ -> null }, attempts = 0) }
    }
}
