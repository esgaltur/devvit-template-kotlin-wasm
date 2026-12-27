package devvit.bridge

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeviceStorageTest {
    /** A browser that refuses storage, as embedded pages may. */
    private object Refusing : DeviceStorage {
        override fun read(key: String): String? = null

        override fun write(key: String, value: String) = Unit
    }

    @Test
    fun whatTheBrowserRefusesStaysForTheSession() {
        val storage = SessionBackedStorage(Refusing)
        storage.write("copy", "3 stars")
        assertEquals("3 stars", storage.read("copy"))
        storage.remove("copy")
        assertNull(storage.read("copy"))
    }

    @Test
    fun durableStorageWinsOverTheSession() {
        val durable = MemoryStorage()
        val storage = SessionBackedStorage(durable)
        storage.write("copy", "new")
        assertEquals("new", durable.read("copy"))
        durable.write("copy", "from another tab")
        assertEquals("from another tab", storage.read("copy"))
    }

    @Test
    fun playersOnOneDeviceDoNotSeeEachOther() {
        val device = MemoryStorage()
        val ann = PlayerStorage(device, "game", PlayerStorage.owner("t5_sub", "t2_ann"))
        val bob = PlayerStorage(device, "game", PlayerStorage.owner("t5_sub", "t2_bob"))
        ann.write("progress", "ann's")
        assertNull(bob.read("progress"))
        assertEquals("ann's", device.read("game.t5_sub.t2_ann.progress"))
        assertEquals("reddit.guest", PlayerStorage.owner(null, null))
        bob.remove("progress")
        assertEquals("ann's", ann.read("progress"))
    }
}
