package app.pocketune.ui

import android.app.Activity
import android.util.Log
import android.view.View
import android.widget.TextView
import app.pocketune.R
import app.pocketune.download.Clip
import app.pocketune.download.Engine
import app.pocketune.download.Stream
import app.pocketune.download.YouTubeVideo
import app.pocketune.player.Audition
import app.pocketune.player.Player
import app.pocketune.player.PlayerService
import app.pocketune.player.PreviewPlayer
import app.pocketune.util.mainThread
import kotlin.concurrent.thread

private const val NO_PREVIEW = "This link can't be previewed. You can still download all of it."

/**
 * Listen to a link, choose the part to keep, then [download] it (null for all of it).
 * A YouTube video plays in YouTube's own player; anything else once its stream is found.
 */
fun showPreviewSheet(activity: Activity, url: String, download: (Clip?) -> Unit) {
    val sheet = Sheet(activity, "Choose the part", "Loading the preview…")
    var closed = false
    var playing: PreviewPlayer? = null
    var ticker: Runnable? = null
    sheet.onDismiss {
        closed = true
        ticker?.let { mainThread.removeCallbacks(it) }
        playing?.release()
    }
    sheet.show()

    val context = activity.applicationContext

    fun drop() {
        ticker?.let { mainThread.removeCallbacks(it) }
        playing?.release()
        playing = null
        sheet.body.removeAllViews()
    }

    fun control(player: PreviewPlayer) {
        playing = player
        val controls = PartControls(sheet, player, YouTubeVideo.startMs(url)) {
            sheet.dismiss()
            download(it)
        }
        ticker = object : Runnable {
            override fun run() {
                player.tick()
                controls.refresh()
                mainThread.postDelayed(this, 100)
            }
        }.also { it.run() }
    }

    fun pauseSong() {
        if (Player.playing) PlayerService.send(activity, PlayerService.TOGGLE)
    }

    /** So a slow or failed preview doesn't stand in the way of downloading. */
    fun offerWhole() = sheet.add(R.layout.preview_whole).setOnClickListener {
        sheet.dismiss()
        download(null)
    }

    /** A site refuses an outdated downloader, so a failure updates it and tries once more. */
    fun load(retried: Boolean) {
        sheet.body.removeAllViews()
        offerWhole()
        fun failed(why: Throwable?) {
            Log.e("Preview", "can't preview $url", why)
            drop()
            if (retried) {
                sheet.subtitle = NO_PREVIEW
                offerWhole()
                return
            }
            sheet.subtitle = "Updating downloader…"
            thread {
                runCatching { Engine.update(context) }
                mainThread.post { if (!closed) load(retried = true) }
            }
        }
        thread {
            val found = runCatching { Stream.find(context, url) }
            mainThread.post {
                if (closed) return@post
                val stream = found.getOrElse { return@post failed(it) }
                pauseSong()
                sheet.subtitle = stream.title
                sheet.body.removeAllViews()
                control(Audition(activity, stream) { failed(null) })
            }
        }
    }

    val video = YouTubeVideo.idOf(url)
    if (video == null) {
        load(retried = false)
        return
    }
    pauseSong()
    val youtube = YouTubePlayer(sheet.context, video, onTitle = { sheet.subtitle = it }) {
        // Some videos can't be embedded.
        drop()
        sheet.subtitle = "Loading the preview…"
        load(retried = false)
    }
    val width = activity.resources.displayMetrics.widthPixels - activity.dp(44)
    sheet.body.addView(youtube.view, sheet.rowParams(width * 9 / 16))
    control(youtube)
}

/** The preview sheet's buttons. Times are whole seconds, as they are shown. */
private const val NUDGE_MS = 5000L

private class PartControls(
    sheet: Sheet,
    private val player: PreviewPlayer,
    /** The time the link points at: the part starts there, and so does playing. */
    linked: Long,
    done: (Clip?) -> Unit,
) {
    private val content = sheet.add(R.layout.sheet_preview)
    private val bar = view<PartBar>(R.id.preview_bar)
    private var start = linked
    private var playLinked = linked > 0
    /** 0 means "to the end". */
    private var end = 0L
    private val length get() = player.lengthMs ?: 0

    init {
        bar.onDrag = { grip, ms ->
            when (grip) {
                Grip.POSITION -> Unit // one jump, on letting go
                Grip.START -> setStart(ms.coerceAtMost(endOrLength() - 1000))
                Grip.END -> setEnd(ms.coerceAtLeast(start + 1000))
            }
            refresh()
        }
        // Letting go of a handle plays from the new point, like the buttons below.
        bar.onRelease = { grip ->
            when (grip) {
                Grip.POSITION -> player.seek(bar.dotMs)
                Grip.START -> playStart()
                Grip.END -> playEnd()
            }
        }
        click(R.id.preview_part) { if (player.playing) player.pause() else playStart() }
        // YouTube's player has its own play button on the video.
        view<View>(R.id.preview_part).visibility = shownIf(player !is YouTubePlayer)
        // Nudging a point plays it: the new beginning, or the last seconds before the new end.
        point(
            R.id.preview_start,
            set = { setStart(it) },
            nudge = { setStart(start + it); playStart() },
        )
        point(
            R.id.preview_end,
            set = { setEnd(it) },
            nudge = { setEnd(endOrLength() + it); playEnd() },
        )
        click(R.id.preview_download) {
            val whole = start == 0L && (end == 0L || end >= length / 1000 * 1000)
            done(if (whole) null else Clip(start, end))
        }
        // Stop when the user leaves the app.
        content.viewTreeObserver.addOnWindowFocusChangeListener { focused -> if (!focused) player.pause() }
    }

    private fun point(id: Int, set: (Long) -> Unit, nudge: (Long) -> Unit) {
        val line = view<View>(id)
        line.findViewById<View>(R.id.point_here).setOnClickListener { set(player.positionMs); refresh() }
        line.findViewById<View>(R.id.point_less).setOnClickListener { nudge(-NUDGE_MS); refresh() }
        line.findViewById<View>(R.id.point_more).setOnClickListener { nudge(NUDGE_MS); refresh() }
    }

    private fun playStart() = player.play(start, endOrLength())

    /** The last seconds before the end. */
    private fun playEnd() = player.play((endOrLength() - 3000).coerceAtLeast(start), endOrLength())

    private fun endOrLength() = if (end > 0) end else if (length > 0) length else Long.MAX_VALUE

    /** A start at or past the end moves the end out of the way, and the other way round. */
    private fun setStart(ms: Long) {
        start = wholeSeconds(ms)
        if (end in 1..start) end = 0
    }

    private fun setEnd(ms: Long) {
        end = wholeSeconds(ms).coerceAtLeast(1000)
        if (start >= end) start = 0
    }

    private fun wholeSeconds(ms: Long) =
        ms.coerceIn(0, if (length > 0) length else Long.MAX_VALUE) / 1000 * 1000

    fun refresh() {
        // Playing can only begin once the player is ready, which is when it knows the length.
        if (playLinked && length > 0) {
            playLinked = false
            if (start >= length) start = 0 else playStart()
        }
        val position = player.positionMs
        text(R.id.preview_position, "${time(bar.dotMs)} / ${if (length > 0) time(length) else "…"}")
        text(R.id.preview_part, if (player.playing) "Pause" else "▶ Play my part")
        val to = if (end > 0) end else length
        bar.show(length, start, to, player.positionMs)
        label(R.id.preview_start, "Start here: ${time(start)}")
        label(R.id.preview_end, "End here: ${time(to)}")
        text(R.id.preview_download, "Download ${time((to - start).coerceAtLeast(0))} of it")
    }

    private fun text(id: Int, value: String) = show(view(id), value)

    private fun label(point: Int, value: String) = show(view<View>(point).findViewById(R.id.point_here), value)

    private fun show(view: TextView, value: String) {
        if (view.text.toString() != value) view.text = value
    }

    private fun click(id: Int, action: () -> Unit) = view<View>(id).setOnClickListener {
        action()
        refresh()
    }

    private fun <T : View> view(id: Int): T = content.findViewById(id)
}
