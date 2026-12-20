package app.pocketune.remote

import android.os.SystemClock
import app.pocketune.download.DownloadQueue
import app.pocketune.util.Signal
import app.pocketune.util.mainThread

/**
 * Whether Claude is at work, what it is doing and what it said. The app only hears from the PC
 * when asked for something, so "at work" means lately. Main thread only.
 */
object Presence {
    private const val QUIET_MS = 60_000L
    private const val KEPT = 20
    val changed = Signal()

    var mood = Mood.THINKING
        private set
    var notes: List<String> = emptyList()
        private set
    private var lastSeen: Long? = null

    val active: Boolean
        get() = lastSeen?.let { SystemClock.elapsedRealtime() - it < QUIET_MS || downloading } ?: false

    private val downloading get() = mood == Mood.DOWNLOADING && DownloadQueue.next() != null

    private val fade = Runnable { changed.emit() }

    private val queueWatch: () -> Unit = {
        if (mood == Mood.DOWNLOADING && DownloadQueue.next() == null) seen(Mood.DONE)
    }

    init {
        DownloadQueue.changed.add(queueWatch)
    }

    /** The PC asked for something. A null [doing] keeps the current mood. */
    fun seen(doing: Mood? = null) {
        lastSeen = SystemClock.elapsedRealtime()
        doing?.let { mood = it }
        mainThread.removeCallbacks(fade)
        mainThread.postDelayed(fade, QUIET_MS)
        changed.emit()
    }

    fun say(note: String) {
        notes = (notes + note).takeLast(KEPT)
        seen()
    }

    fun clear() {
        lastSeen = null
        notes = emptyList()
        mainThread.removeCallbacks(fade)
        changed.emit()
    }
}
