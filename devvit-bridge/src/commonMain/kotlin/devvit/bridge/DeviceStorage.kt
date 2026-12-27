package devvit.bridge

/**
 * Small texts kept on this device, such as a copy of the progress or a half-finished level.
 *
 * Inside Reddit the browser ties them to one version of the app: Reddit's address for the web view
 * contains it, so after every update they are gone. They are a quick copy there, never the only place
 * for something that matters. Embedded pages may also be refused storage altogether. So
 * implementations never throw: storage that is not there reads nothing and writes nothing.
 */
interface DeviceStorage {
    fun read(key: String): String?

    fun write(key: String, value: String)

    fun remove(key: String) = Unit

    /** `DeviceStorage.forPlayer` in a browser. */
    companion object
}

/** Storage in memory, for one session; for tests and for platforms without anything better. */
class MemoryStorage : DeviceStorage {
    private val values = mutableMapOf<String, String>()

    override fun read(key: String): String? = values[key]

    override fun write(key: String, value: String) {
        values[key] = value
    }

    override fun remove(key: String) {
        values.remove(key)
    }
}

/**
 * Remembers for this session what [durable] storage refuses, as browsers may do inside an embedded
 * page. What was written is read back for the rest of the session either way.
 */
class SessionBackedStorage(private val durable: DeviceStorage) : DeviceStorage {
    private val session = MemoryStorage()

    override fun read(key: String): String? = durable.read(key) ?: session.read(key)

    override fun write(key: String, value: String) {
        session.write(key, value)
        durable.write(key, value)
    }

    override fun remove(key: String) {
        session.remove(key)
        durable.remove(key)
    }
}

/**
 * Keeps the keys of one [owner] of [app] apart from everybody else's, under `<app>.<owner>.<key>`.
 * Reddit's address for the game contains neither subreddit nor player, so without this players
 * sharing a device would see each other's data. `DeviceStorage.forPlayer` sets it up in a post.
 */
class PlayerStorage(private val storage: DeviceStorage, app: String, owner: String) : DeviceStorage {
    private val prefix = "$app.$owner."

    override fun read(key: String): String? = storage.read(prefix + key)

    override fun write(key: String, value: String) = storage.write(prefix + key, value)

    override fun remove(key: String) = storage.remove(prefix + key)

    companion object {
        /** The owner inside Reddit: one player in one subreddit; without a player, all guests of it share. */
        fun owner(subredditId: String?, userId: String?): String = "${subredditId ?: "reddit"}.${userId ?: "guest"}"

        /** The owner outside Reddit, in a plain browser tab. */
        const val LOCAL: String = "local"
    }
}
