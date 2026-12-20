package app.pocketune.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import app.pocketune.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Release(val version: Int, val apkUrl: String)

/** Fetches new versions of the app from its GitHub releases. Call off the main thread. */
object AppUpdater {
    /** The newer release, or null if this is the latest. */
    fun check(): Release? {
        val json = JSONObject(
            open("https://api.github.com/repos/${BuildConfig.REPO}/releases/latest")
                .inputStream.bufferedReader().use { it.readText() }
        )
        val version = json.getString("tag_name").removePrefix("v").toInt()
        if (version <= BuildConfig.VERSION_CODE) return null
        val assets = json.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .first { it.getString("name").endsWith(".apk") }
        return Release(version, apk.getString("browser_download_url"))
    }

    /** Downloads the new version and hands it to Android, which asks the user to confirm. */
    fun install(context: Context, release: Release) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        // Android skips its confirmation when an app updates itself (after the first time).
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("app.apk", 0, -1).use { out ->
                    open(release.apkUrl).inputStream.use { it.copyTo(out) }
                    session.fsync(out)
                }
                val result = PendingIntent.getBroadcast(
                    context, id, Intent(context, InstallReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(result.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
    }
}
