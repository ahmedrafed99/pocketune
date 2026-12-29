package app.pocketune.util

import android.content.Context
import android.content.SharedPreferences

/** Small values that must survive the app being closed. */
object Prefs {
    private lateinit var store: SharedPreferences

    fun init(context: Context) {
        store = context.getSharedPreferences("state", Context.MODE_PRIVATE)
    }

    var track by StringPref("track")
    var search by StringPref("search")
    var presets by StringPref("presets")
    var pendingLinks: Set<String>
        get() = store.getStringSet("pending", emptySet())!!.toSet()
        set(value) = store.edit().putStringSet("pending", value).apply()
    /** JSON of how often each song and playlist was played. */
    var playCounts by StringPref("playCounts")
    var playlists by StringPref("userPlaylists")
    /** The playlist or artist being played; empty for the whole library. */
    var queue by StringPref("queue")
    /** The playlist or artist being looked at; empty for the list of them. */
    var openGroup by StringPref("openPlaylist")
    /** Which [app.pocketune.ui.Tab] is showing. */
    var tab by IntPref("tab")
    var wifiOnly by BoolPref("wifiOnly", default = true)
    /** Songs the user deleted, so downloading a playlist again doesn't bring them back. */
    var deletedSongs: Set<String>
        get() = store.getStringSet("deleted", emptySet())!!.toSet()
        set(value) = store.edit().putStringSet("deleted", value).apply()

    /** Playlist songs found to be gone, so checking a playlist doesn't offer them. */
    var unavailableSongs: Set<String>
        get() = store.getStringSet("unavailable", emptySet())!!.toSet()
        set(value) = store.edit().putStringSet("unavailable", value).apply()
    var remoteOn by BoolPref("remoteOn")
    var remoteToken by StringPref("remoteToken")
    var remotePort by IntPref("remotePort")
    var positionMs by IntPref("position")
    /** Loop the current song. (A new key: the old "repeat" held an Int.) */
    var repeatSong by BoolPref("repeatSong")
    var skippedVersion by IntPref("skippedVersion")
    var scrollIndex by IntPref("scrollIndex")
    var scrollOffset by IntPref("scrollOffset")
    var shuffle by BoolPref("shuffle")
    var playerOpen by BoolPref("playerOpen")
    var askedBattery by BoolPref("askedBattery")
    var engineCheckedAt by LongPref("engineCheckedAt")
    var appCheckedAt by LongPref("appCheckedAt")

    private class StringPref(val key: String) {
        operator fun getValue(owner: Any, p: Any?): String = store.getString(key, "")!!
        operator fun setValue(owner: Any, p: Any?, value: String) = store.edit().putString(key, value).apply()
    }

    private class IntPref(val key: String) {
        operator fun getValue(owner: Any, p: Any?) = store.getInt(key, 0)
        operator fun setValue(owner: Any, p: Any?, value: Int) = store.edit().putInt(key, value).apply()
    }

    private class LongPref(val key: String) {
        operator fun getValue(owner: Any, p: Any?) = store.getLong(key, 0L)
        operator fun setValue(owner: Any, p: Any?, value: Long) = store.edit().putLong(key, value).apply()
    }

    private class BoolPref(val key: String, val default: Boolean = false) {
        operator fun getValue(owner: Any, p: Any?) = store.getBoolean(key, default)
        operator fun setValue(owner: Any, p: Any?, value: Boolean) = store.edit().putBoolean(key, value).apply()
    }
}
