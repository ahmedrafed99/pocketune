package app.pocketune.download

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONObject

/** Where a link's audio can be played from without saving it, and what to send when asking for it. */
data class Stream(val url: String, val title: String, val headers: Map<String, String>) {
    companion object {
        /** Needs the network and takes a few seconds: not for the main thread. */
        fun find(context: Context, link: String): Stream {
            Engine.ready(context)
            Engine.updateIfStale(context)
            val request = Engine.preferOpus(YoutubeDLRequest(link))
                // A plain file if there is one: the player can't open every kind of stream.
                .addOption("-f", "ba[protocol^=http]/b[protocol^=http]/ba/b")
                .addOption("--no-playlist")
                .addOption("--dump-single-json")
            val info = JSONObject(YoutubeDL.execute(request).out)
            val headers = info.optJSONObject("http_headers") ?: JSONObject()
            return Stream(
                info.getString("url"),
                info.optString("title"),
                headers.keys().asSequence().associateWith { headers.getString(it) },
            )
        }
    }
}
