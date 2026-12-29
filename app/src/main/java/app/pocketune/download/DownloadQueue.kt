package app.pocketune.download

import app.pocketune.util.Network
import app.pocketune.util.Prefs
import app.pocketune.util.Signal

data class Job(
    /** A [Link.key]: the link, plus which part of it if not all. */
    val url: String,
    val title: String = Link.parse(url).url,
    val progress: Int = 0,
    val status: String = "Waiting…",
    val error: String? = null,
    /** "3 of 40 · " while in a playlist. */
    val count: String = "",
    /** The user chose "Download now" for this one. */
    val allowMobile: Boolean = false,
) {
    val waitingForWifi get() = error == null && !allowMobile && !Network.mayDownload()
}

/** Links being downloaded. Unfinished ones are remembered across restarts. */
object DownloadQueue {
    val changed = Signal()

    @Volatile
    var jobs: List<Job> = emptyList()
        private set

    /** Links finished since the app started, with what came of them. */
    @Volatile
    var finished: List<Pair<String, String>> = emptyList()
        private set

    @Synchronized
    fun finish(url: String, result: String) {
        finished = (finished + (url to result)).takeLast(20)
        remove(url)
    }

    fun init() {
        jobs = Prefs.pendingLinks.map { Job(it) }
    }

    @Synchronized
    fun add(url: String) = set(jobs.filter { it.url != url } + Job(url))

    @Synchronized
    fun remove(url: String) = set(jobs.filter { it.url != url })

    /** Returns false, and tells nobody, when [change] leaves the job as it was. */
    @Synchronized
    fun update(url: String, change: (Job) -> Job): Boolean {
        val updated = jobs.map { if (it.url == url) change(it) else it }
        if (updated == jobs) return false
        set(updated)
        return true
    }

    /** The next link that may be downloaded on the current connection. */
    fun next() = jobs.firstOrNull { it.error == null && !it.waitingForWifi }

    fun contains(url: String) = jobs.any { it.url == url }

    private fun set(updated: List<Job>) {
        jobs = updated
        Prefs.pendingLinks = updated.map { it.url }.toSet()
        changed.emit()
    }
}
