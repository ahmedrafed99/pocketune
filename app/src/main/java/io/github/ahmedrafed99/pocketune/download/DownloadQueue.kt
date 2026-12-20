package io.github.ahmedrafed99.pocketune.download

import io.github.ahmedrafed99.pocketune.util.Prefs
import io.github.ahmedrafed99.pocketune.util.Signal

data class Job(
    val url: String,
    val title: String = url,
    val progress: Int = 0,
    val status: String = "Waiting…",
    val error: String? = null,
)

/** Links being downloaded. Unfinished ones are remembered across restarts. */
object DownloadQueue {
    val changed = Signal()

    @Volatile
    var jobs: List<Job> = emptyList()
        private set

    fun init() {
        jobs = Prefs.pendingLinks.map { Job(it) }
    }

    @Synchronized
    fun add(url: String) = set(jobs.filter { it.url != url } + Job(url))

    @Synchronized
    fun remove(url: String) = set(jobs.filter { it.url != url })

    @Synchronized
    fun update(url: String, change: (Job) -> Job) = set(jobs.map { if (it.url == url) change(it) else it })

    fun next() = jobs.firstOrNull { it.error == null }

    fun contains(url: String) = jobs.any { it.url == url }

    private fun set(updated: List<Job>) {
        jobs = updated
        Prefs.pendingLinks = updated.map { it.url }.toSet()
        changed.emit()
    }
}
