package app.pocketune.download

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import android.widget.Toast
import app.pocketune.ui.songCount
import app.pocketune.util.mainThread
import com.yausername.youtubedl_android.YoutubeDL
import app.pocketune.util.Notifications
import java.util.concurrent.Executors

/** Keeps downloads running while the app is in the background or the screen is off. */
class DownloadService : Service() {
    private val worker = Executors.newSingleThreadExecutor()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(Notifications.DOWNLOAD_ID, notification())
        worker.execute {
            val lock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pocketune:download")
            lock.acquire(6 * 60 * 60 * 1000L)
            try {
                while (true) run(DownloadQueue.next() ?: break)
            } finally {
                if (lock.isHeld) lock.release()
                stopSelfResult(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun run(job: Job) {
        fun status(text: String) = DownloadQueue.update(job.url) { it.copy(status = text) }
        try {
            status("Preparing…")
            Engine.ready(this)
            Engine.updateIfStale(this)
            status("Starting…")
            val done = try {
                attempt(job.url)
            } catch (e: YoutubeDL.CanceledException) {
                throw e
            } catch (e: Exception) {
                // A site may have changed: retry once if a newer downloader exists.
                status("Updating downloader…")
                val updated = runCatching { Engine.update(this) }.getOrDefault(false)
                if (!updated || !DownloadQueue.contains(job.url)) throw e
                attempt(job.url)
            }
            val summary = if (done.added == 0) "Nothing new to add" else "Added ${songCount(done.added)}"
            val result = if (done.unavailable == 0) summary else "$summary, ${done.unavailable} unavailable"
            DownloadQueue.finish(job.url, result)
            report(result)
        } catch (e: YoutubeDL.CanceledException) {
            DownloadQueue.remove(job.url)
            Downloader.discard(job.url) // again: the process may still have been writing
        } catch (e: Exception) {
            Log.e("DownloadService", "download failed: ${job.url}", e)
            val errors = e.message.orEmpty().lines().filter { it.startsWith("ERROR:") }
            var reason = errors.lastOrNull()?.removePrefix("ERROR:")?.trim()
                ?: "Download failed. Check the link and your connection."
            // The rest of a playlist is saved; retrying only fetches what is missing.
            if (Link.isPlaylist(Link.parse(job.url).url) && errors.isNotEmpty()) reason = "${errors.size} couldn't be downloaded. $reason"
            DownloadQueue.update(job.url) { it.copy(error = reason) }
        }
    }

    private fun report(text: String) = mainThread.post {
        Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()
    }

    private fun attempt(url: String) = Downloader.download(this, url) {
        Notifications.show(this, Notifications.DOWNLOAD_ID, notification())
    }

    private fun notification() = DownloadQueue.next().let { job ->
        Notifications.builder(this, Notifications.DOWNLOADS)
            .setContentTitle(job?.title ?: "Downloading")
            .setContentText(job?.status)
            .setProgress(100, job?.progress ?: 0, job == null || job.progress == 0)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        worker.shutdown()
    }

    companion object {
        fun add(context: Context, url: String) {
            DownloadQueue.add(url)
            resume(context)
        }

        /** Downloads a waiting link even though this is not Wi-Fi. */
        fun downloadNow(context: Context, url: String) {
            DownloadQueue.update(url) { it.copy(allowMobile = true) }
            resume(context)
        }

        fun resume(context: Context) {
            if (DownloadQueue.next() != null) {
                context.startForegroundService(Intent(context, DownloadService::class.java))
            }
        }

        fun cancel(url: String) {
            DownloadQueue.remove(url)
            YoutubeDL.destroyProcessById(url)
            Downloader.discard(url)
        }
    }
}
