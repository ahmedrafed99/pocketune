package io.github.ahmedrafed99.pocketune.download

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import io.github.ahmedrafed99.pocketune.util.Prefs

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

    fun updateIfStale(context: Context) {
        if (System.currentTimeMillis() - Prefs.engineCheckedAt > WEEK_MS) runCatching { update(context) }
    }
}
