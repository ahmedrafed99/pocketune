package app.pocketune.download

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import org.json.JSONObject

/** Looks songs up by name. Needs the network and takes a few seconds: not for the main thread. */
object Search {
    private const val RESULTS = 5

    fun find(context: Context, query: String): JSONArray {
        Engine.ready(context)
        Engine.updateIfStale(context)
        val request = YoutubeDLRequest("ytsearch$RESULTS:$query")
            .addOption("--flat-playlist")
            .addOption("--dump-single-json")
        val entries = JSONObject(YoutubeDL.execute(request).out).getJSONArray("entries")
        return JSONArray((0 until entries.length()).map { entries.getJSONObject(it) }.map {
            JSONObject().put("title", it.optString("title"))
                .put("uploader", it.optString("uploader", it.optString("channel")))
                .put("seconds", it.optInt("duration"))
                .put("url", it.getString("url"))
        })
    }
}
