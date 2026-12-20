package app.pocketune.ui.stage

import android.app.Activity
import android.os.SystemClock
import android.view.View
import app.pocketune.R
import app.pocketune.download.DownloadQueue
import app.pocketune.library.Covers
import app.pocketune.library.CoverImages
import app.pocketune.library.Library
import app.pocketune.library.Playlists
import app.pocketune.remote.Presence
import app.pocketune.util.mainThread

/** Opens the stage when Claude changes something, and closes it when the show is over. */
class StageDirector(private val activity: Activity) : Scene.Cast {
    private val view: StageView = activity.findViewById(R.id.stage)
    private val scene = Scene(this)
    private var shelf = Shelf()
    private var dismissed = false
    private var touched = 0L
    private var celebrated = true
    private var quietSince = 0L

    private val watch: () -> Unit = { look() }
    private val signals = listOf(Library.changed, Playlists.changed, DownloadQueue.changed, Presence.changed)

    private val curtain = object : Runnable {
        override fun run() {
            if (!isOpen) return
            val now = SystemClock.uptimeMillis()
            val busy = !scene.timeline.idle || scene.cards.any { it.link != null }
            if (busy) quietSince = now
            else if (now - quietSince > CHEER_AFTER_MS && !celebrated) {
                celebrated = true
                scene.celebrate()
            } else if (now - quietSince > CLOSE_AFTER_MS) close()
            mainThread.postDelayed(this, 300)
        }
    }

    val isOpen get() = view.visibility == View.VISIBLE

    init {
        view.scene = scene
        view.setOnClickListener {
            dismissed = true
            close()
        }
    }

    fun start() {
        shelf = current()
        signals.forEach { it.add(watch) }
    }

    fun stop() {
        signals.forEach { it.remove(watch) }
        close()
    }

    /** Someone is using the app: don't jump in front of them. */
    fun touched() {
        touched = SystemClock.uptimeMillis()
    }

    private fun close() {
        view.visibility = View.GONE
        mainThread.removeCallbacks(curtain)
        scene.reset()
    }

    private fun look() {
        if (!Presence.active) dismissed = false
        val before = shelf
        shelf = current()
        if (!Presence.active || dismissed) return
        val acts = changes(before, shelf)
        if (acts.isEmpty()) return
        if (!isOpen) {
            if (SystemClock.uptimeMillis() - touched < HANDS_OFF_MS) return
            scene.reset()
            view.visibility = View.VISIBLE
            quietSince = SystemClock.uptimeMillis()
            mainThread.post(curtain)
        }
        celebrated = false
        acts.forEach(scene::play)
    }

    private fun current() = Shelf(
        Library.tracks.associate { it.file to it.title },
        Playlists.all.associate { it.id to Box(it.name, it.files) },
        DownloadQueue.jobs.filter { it.error == null }.map { it.url }.toSet(),
    )

    override fun card(file: String, x: Float, y: Float): Card {
        val track = Library.find(file)
        return Card(file, track?.title ?: "Song", track?.artist.orEmpty(), x, y).also { card ->
            val cover = track?.let { Covers.fileOf(it) }?.takeIf { it.exists() }
            card.cover = cover?.let { CoverImages.load(it, activity.resources.displayMetrics.density.toInt() * 48) }
        }
    }

    override fun folderName(id: String) = Playlists.find(id)?.name ?: shelf.playlists[id]?.name ?: "Playlist"

    override fun folderCount(id: String) = Playlists.find(id)?.files?.size ?: 0

    private companion object {
        const val HANDS_OFF_MS = 6_000L
        const val CHEER_AFTER_MS = 2_500L
        const val CLOSE_AFTER_MS = 7_000L
    }
}
