package app.pocketune.remote

import android.content.Context
import app.pocketune.download.DownloadQueue
import app.pocketune.download.DownloadService
import app.pocketune.download.Search
import org.json.JSONArray
import org.json.JSONObject

/** Finding songs online and downloading them. */
fun downloadTools(context: Context) = listOf(
    Tool(
        "search_songs", "Search YouTube. Returns title, uploader, length and url of the best matches.",
        listOf(Param("query", "Song and artist")), Mood.SEARCHING,
    ) { Search.find(context, it.getString("query")) },
    Tool(
        "download", "Queue links (songs or playlists) for download. Check download_status afterwards.",
        listOf(Param("urls", "Links to download", list = true)), Mood.DOWNLOADING,
    ) { args ->
        val urls = args.strings("urls")
        require(urls.all { it.startsWith("http://") || it.startsWith("https://") }) { "Links must start with http" }
        onMain {
            urls.forEach { DownloadQueue.add(it) }
            // Android can refuse to start the download while the app is in the background.
            runCatching { DownloadService.resume(context) }.fold(
                { "Queued ${urls.size}." },
                { "Queued ${urls.size}. Android will start them when Pocketune is next opened." },
            )
        }
    },
    Tool("download_status", "Downloads that are waiting, running or failed, and the ones finished lately.") {
        onMain {
            val jobs = DownloadQueue.jobs.map {
                JSONObject().put("url", it.url).put("title", it.title)
                    .put("status", it.error ?: if (it.waitingForWifi) "waiting for Wi-Fi" else it.status)
                    .put("failed", it.error != null)
            }
            val finished = DownloadQueue.finished.map { JSONObject().put("url", it.first).put("result", it.second) }
            JSONObject().put("queue", JSONArray(jobs)).put("finished", JSONArray(finished))
        }
    },
    Tool("cancel_download", "Stop a download and drop it from the queue.", listOf(Param("url", "Its link"))) {
        val url = it.getString("url")
        onMain {
            require(DownloadQueue.contains(url)) { "That link is not in the queue" }
            DownloadService.cancel(url)
            "Cancelled."
        }
    },
)

fun JSONObject.strings(key: String): List<String> =
    getJSONArray(key).let { array -> (0 until array.length()).map { array.getString(it) } }
