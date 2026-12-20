package io.github.ahmedrafed99.pocketune

import android.app.Application
import io.github.ahmedrafed99.pocketune.download.DownloadQueue
import io.github.ahmedrafed99.pocketune.library.Library
import io.github.ahmedrafed99.pocketune.player.Player
import io.github.ahmedrafed99.pocketune.util.Notifications
import io.github.ahmedrafed99.pocketune.util.Prefs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Notifications.init(this)
        Library.init(this)
        DownloadQueue.init()
        Player.init(this)
    }
}
