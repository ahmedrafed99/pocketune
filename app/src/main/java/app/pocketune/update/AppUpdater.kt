package app.pocketune.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File
import java.io.IOException
import app.pocketune.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Release(val version: Int, val apkUrl: String, val size: Long)

/** Fetches new versions of the app from its GitHub releases. Call off the main thread. */
object AppUpdater {
    /** The newer release, or null if this is the latest. */
    fun check(): Release? {
        if (BuildConfig.DEBUG) return null // releases are a different app from the dev build
        val json = JSONObject(
            open("https://api.github.com/repos/${BuildConfig.REPO}/releases/latest")
                .inputStream.bufferedReader().use { it.readText() }
        )
        val version = json.getString("tag_name").removePrefix("v").toInt()
        if (version <= BuildConfig.VERSION_CODE) return null
        val assets = json.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .first { it.getString("name").endsWith(".apk") }
        return Release(version, apk.getString("browser_download_url"), apk.getLong("size"))
    }

    private fun folder(context: Context) = File(context.cacheDir, "updates")

    private fun fileOf(context: Context, release: Release) = File(folder(context), "${release.version}.apk")

    fun isDownloaded(context: Context, release: Release) = fileOf(context, release).length() == release.size

    /** Fetches the new version, unless it is already here, and returns its file. */
    @Synchronized
    fun download(context: Context, release: Release): File {
        val apk = fileOf(context, release)
        if (isDownloaded(context, release)) return apk
        clear(context)
        val part = File(apk.path + ".part").apply { parentFile?.mkdirs() }
        open(release.apkUrl).inputStream.use { from -> part.outputStream().use { from.copyTo(it) } }
        if (part.length() != release.size || !part.renameTo(apk)) throw IOException("The download is incomplete")
        return apk
    }

    /** Deletes downloaded versions. */
    fun clear(context: Context) {
        folder(context).deleteRecursively()
    }

    /** Hands a downloaded version to Android, which may ask the user to confirm. */
    fun install(context: Context, apk: File) {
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
                    apk.inputStream().use { it.copyTo(out) }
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
