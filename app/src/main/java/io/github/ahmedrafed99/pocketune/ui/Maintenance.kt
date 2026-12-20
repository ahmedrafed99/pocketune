package io.github.ahmedrafed99.pocketune.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import io.github.ahmedrafed99.pocketune.download.Engine
import io.github.ahmedrafed99.pocketune.update.AppUpdater
import io.github.ahmedrafed99.pocketune.update.Release
import io.github.ahmedrafed99.pocketune.util.Prefs
import io.github.ahmedrafed99.pocketune.util.mainThread
import kotlin.concurrent.thread

/** Updates and the battery exemption. */
class Maintenance(private val activity: Activity) {
    private val dayMs = 24 * 60 * 60 * 1000L

    fun checkForUpdateDaily() {
        if (System.currentTimeMillis() - Prefs.appCheckedAt > dayMs) checkForUpdate(silent = true)
    }

    fun checkForUpdate(silent: Boolean = false) {
        inBackground(silent, "Couldn't check for updates", { AppUpdater.check() }) { release ->
            Prefs.appCheckedAt = System.currentTimeMillis()
            if (release != null) offer(release) else if (!silent) toast("You have the latest version")
        }
    }

    fun updateDownloader() {
        toast("Checking the downloader…")
        inBackground(false, "Couldn't update the downloader", { Engine.update(activity.applicationContext) }) {
            toast(if (it) "Downloader updated" else "Downloader is already up to date")
        }
    }

    /** Some phones stop background apps unless they are excluded from battery saving. */
    @SuppressLint("BatteryLife")
    fun allowBackground(askedByUser: Boolean) {
        val power = activity.getSystemService(PowerManager::class.java)
        if (power.isIgnoringBatteryOptimizations(activity.packageName)) {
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
        if (activity.isFinishing) return
        AlertDialog.Builder(activity)
            .setTitle("New version available")
            .setMessage("Version 1.${release.version} is ready. Your songs are kept.")
            .setPositiveButton("Update") { _, _ -> install(release) }
            .setNegativeButton("Later", null)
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
