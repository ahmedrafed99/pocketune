package app.pocketune.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import app.pocketune.download.Engine
import app.pocketune.player.Player
import app.pocketune.update.AppUpdater
import app.pocketune.update.Release
import app.pocketune.util.Prefs
import app.pocketune.util.mainThread
import kotlin.concurrent.thread

/** Updates and the battery exemption. */
class Maintenance(private val activity: Activity) {
    /** Keeps quick app switching from asking GitHub over and over. */
    private val pauseMs = 5 * 60 * 1000L
    private var offering: AlertDialog? = null

    /** Called on every open. Stays quiet while music plays, so nothing pops up while driving. */
    fun checkForUpdateOnOpen() {
        if (!Player.playing && System.currentTimeMillis() - Prefs.appCheckedAt > pauseMs) checkAppQuietly()
    }

    /** The button: brings both the downloader and the app up to date. */
    fun checkForUpdates() {
        toast("Checking for updates…")
        val context = activity.applicationContext
        inBackground(false, "Couldn't check for updates", {
            val downloader = runCatching { Engine.update(context) }
            downloader to AppUpdater.check()
        }) { (downloader, release) ->
            val state = downloader.fold(
                { if (it) "Downloader updated." else "Downloader is up to date." },
                { "Couldn't update the downloader." },
            )
            if (release == null) toast("$state You have the latest app.")
            else {
                toast(state)
                offer(release)
            }
        }
    }

    private fun checkAppQuietly() {
        inBackground(true, "", { AppUpdater.check() }) { release ->
            Prefs.appCheckedAt = System.currentTimeMillis()
            if (release != null && release.version != Prefs.skippedVersion) offer(release)
        }
    }

    val backgroundAllowed: Boolean
        get() = activity.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(activity.packageName)

    /** Some phones stop background apps unless they are excluded from battery saving. */
    @SuppressLint("BatteryLife")
    fun allowBackground(askedByUser: Boolean) {
        if (backgroundAllowed) {
            if (askedByUser) toast("Background playback is already allowed")
            return
        }
        if (!askedByUser && Prefs.askedBattery) return
        Prefs.askedBattery = true
        runCatching {
            activity.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${activity.packageName}"))
            )
        }
    }

    private fun offer(release: Release) {
        if (activity.isFinishing || offering?.isShowing == true) return
        offering = AlertDialog.Builder(activity)
            .setTitle("New version available")
            .setMessage("Version 1.${release.version} is ready. Your songs are kept.")
            .setPositiveButton("Update") { _, _ -> install(release) }
            .setNegativeButton("Later") { _, _ -> Prefs.skippedVersion = release.version }
            .show()
    }

    private fun install(release: Release) {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            toast("Allow installs from Pocketune, then check for updates again")
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
            )
            return
        }
        toast("Downloading the update…")
        inBackground(false, "Update failed", { AppUpdater.install(activity.applicationContext, release) }) {}
    }

    private fun <T> inBackground(silent: Boolean, failure: String, work: () -> T, done: (T) -> Unit) {
        thread {
            val result = runCatching(work)
            mainThread.post {
                result.onSuccess(done).onFailure { if (!silent) toast("$failure. Are you online?") }
            }
        }
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
}
