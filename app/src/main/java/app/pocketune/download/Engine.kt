package app.pocketune.download

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import app.pocketune.util.Prefs

/** Setup and self-update of yt-dlp. Sites change often, so it must stay current. */
object Engine {
    private const val WEEK_MS = 7 * 24 * 60 * 60 * 1000L

    @Synchronized
    fun ready(context: Context) = YoutubeDL.init(context.applicationContext)

    /** Returns true if a newer yt-dlp was installed. Throws when it can't be checked. */
    @Synchronized
    fun update(context: Context): Boolean {
        ready(context)
        val status = YoutubeDL.updateYoutubeDL(context.applicationContext, YoutubeDL.UpdateChannel.STABLE)
        Prefs.engineCheckedAt = System.currentTimeMillis()
        return status == YoutubeDL.UpdateStatus.DONE
    }

    /** Which of a link's audio streams to take, so a preview sounds like what gets saved. */
    fun preferOpus(request: YoutubeDLRequest) = request.addOption("-S", "acodec:opus,abr,+res")

    fun updateIfStale(context: Context) {
        if (System.currentTimeMillis() - Prefs.engineCheckedAt > WEEK_MS) runCatching { update(context) }
    }
}
