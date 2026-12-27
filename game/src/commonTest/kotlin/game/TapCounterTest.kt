package game

import devvit.bridge.DevvitTransport
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TapCounterTest {
    private val sent = mutableListOf<String>()

    /** A counter whose server gives [reply]; null is silence. */
    private fun counter(reply: String?) = TapCounter(DevvitTransport { path, body -> sent += "$path $body"; reply })

    @Test
    fun showsTheTotalOfTheServer() = runTest {
        val counter = counter("""{"type":"taps_response","data":{"total":41}}""")
        counter.load()
        counter.tap()
        assertEquals(42, counter.total)
        assertNull(counter.problem)
    }

    @Test
    fun sendsTapsTogetherAndOnlyOnce() = runTest {
        val counter = counter("""{"type":"add-taps_response","data":{"total":10}}""")
        repeat(3) { counter.tap() }
        counter.sync()
        counter.sync()
        assertEquals(listOf("""/api/add-taps {"type":"add-taps","data":{"count":3}}"""), sent)
        assertEquals(10, counter.total)
    }

    @Test
    fun keepsTapsThatTheServerRefused() = runTest {
        val counter = counter("""{"type":"add-taps_error","code":"server_error","retryable":true,"error":"Not now."}""")
        counter.tap()
        counter.sync()
        assertEquals(1, counter.total)
        assertEquals("Not now.", counter.problem)
    }

    @Test
    fun doesNotRepeatWhatMayHaveBeenCounted() = runTest {
        val counter = counter(null)
        counter.tap()
        counter.sync()
        assertNotNull(counter.problem)
        counter.sync()
        assertEquals(1, sent.size)
    }

    @Test
    fun countsAloneWithoutAServer() = runTest {
        val counter = TapCounter(null)
        counter.load()
        counter.tap()
        counter.sync()
        assertEquals(1, counter.total)
    }
}
