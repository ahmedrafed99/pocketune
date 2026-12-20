package app.pocketune

import android.app.Application
import app.pocketune.download.DownloadQueue
import app.pocketune.effects.Presets
import app.pocketune.library.Library
import app.pocketune.player.Player
import app.pocketune.util.Notifications
import app.pocketune.util.Prefs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Notifications.init(this)
        Library.init(this)
        Presets.init()
        DownloadQueue.init()
        Player.init(this)
    }
}
