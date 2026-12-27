package devvit.bridge

import kotlinx.browser.localStorage

/**
 * The browser's `localStorage`. It can be unavailable (embedded pages, privacy modes) or full; then
 * reads find nothing and writes do nothing.
 */
object LocalStorage : DeviceStorage {
    override fun read(key: String): String? = try {
        localStorage.getItem(key)
    } catch (e: Throwable) {
        null
    }

    override fun write(key: String, value: String) {
        try {
            localStorage.setItem(key, value)
        } catch (e: Throwable) {
            // Refused or full.
        }
    }

    override fun remove(key: String) {
        try {
            localStorage.removeItem(key)
        } catch (e: Throwable) {
            // Refused.
        }
    }
}

/**
 * Storage for whoever plays [app] here: inside a Reddit post one player in one subreddit, in a plain
 * browser tab everybody of this browser. What the browser refuses is kept for the session.
 */
fun DeviceStorage.Companion.forPlayer(app: String): DeviceStorage {
    val owner = if (DevvitWebView.isAvailable) PlayerStorage.owner(DevvitContext.subredditId, DevvitContext.userId) else PlayerStorage.LOCAL
    return PlayerStorage(SessionBackedStorage(LocalStorage), app, owner)
}
