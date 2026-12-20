package app.pocketune

import android.app.Application
import app.pocketune.download.DownloadQueue
import app.pocketune.download.DownloadService
import app.pocketune.download.Downloader
import app.pocketune.effects.Presets
import app.pocketune.library.Covers
import app.pocketune.library.Library
import app.pocketune.library.PlayCounts
import app.pocketune.library.Playlists
import app.pocketune.player.Player
import app.pocketune.util.Network
import app.pocketune.util.Notifications
import app.pocketune.util.Prefs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Notifications.init(this)
        Library.init(this)
        Covers.init(this)
        Playlists.init()
        PlayCounts.init()
        Presets.init()
        DownloadQueue.init()
        Downloader.discardAllBut(DownloadQueue.jobs.map { it.url })
        Player.init(this)
        // Waiting downloads carry on once there is a connection they may use.
        Network.init(this) {
            runCatching { DownloadService.resume(this) } // Android may refuse this from the background
            Covers.fetchMissing()
        }
    }
}
