package app.pocketune.ui

import android.app.Activity
import android.util.Log
import android.view.View
import android.widget.SeekBar
import android.widget.TextView
import app.pocketune.R
import app.pocketune.download.Clip
import app.pocketune.download.Engine
import app.pocketune.download.Stream
import app.pocketune.player.Audition
import app.pocketune.player.Player
import app.pocketune.player.PlayerService
import app.pocketune.util.mainThread
import kotlin.concurrent.thread

private const val NO_PREVIEW = "This link can't be previewed. You can still type the times."

/**
 * Listen to a link, choose the part to keep, then [download] it (null for all of it).
 * The controls appear once the stream is found.
 */
fun showPreviewSheet(activity: Activity, url: String, typed: Clip?, download: (Clip?) -> Unit) {
    val sheet = Sheet(activity, "Choose the part", "Loading the preview…")
    var closed = false
    var audition: Audition? = null
    var ticker: Runnable? = null
    sheet.onDismiss {
        closed = true
        ticker?.let { mainThread.removeCallbacks(it) }
        audition?.release()
    }
    sheet.show()

    val context = activity.applicationContext

    /** A site refuses an outdated downloader, so a failure updates it and tries once more. */
    fun load(retried: Boolean) {
        fun failed(why: Throwable?) {
            Log.e("Preview", "can't preview $url", why)
            ticker?.let { mainThread.removeCallbacks(it) }
            audition?.release()
            audition = null
            sheet.body.removeAllViews()
            if (retried) {
                sheet.subtitle = NO_PREVIEW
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
                if (Player.playing) PlayerService.send(activity, PlayerService.TOGGLE)
                val player = Audition(activity, stream) { failed(null) }
                audition = player
                sheet.subtitle = stream.title
                val controls = PartControls(sheet, player, typed) {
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
        }
    }
    load(retried = false)
}

/** The preview sheet's buttons. Times are whole seconds, as they are shown. */
private class PartControls(sheet: Sheet, private val player: Audition, typed: Clip?, done: (Clip?) -> Unit) {
    private val content = sheet.add(R.layout.sheet_preview)
    private val bar = view<SeekBar>(R.id.preview_bar)
    private var start = typed?.startMs ?: 0
    /** 0 means "to the end". */
    private var end = typed?.endMs ?: 0
    private val length get() = player.lengthMs ?: 0

    init {
        bar.onChange { player.seek(it.toLong()) }
        click(R.id.preview_back) { player.seek((player.positionMs - 10_000).coerceAtLeast(0)) }
        click(R.id.preview_forward) { player.seek(player.positionMs + 10_000) }
        click(R.id.preview_toggle) { if (player.playing) player.pause() else player.play() }
        click(R.id.preview_part) { player.play(start, endOrLength()) }
        // Nudging a point plays it: the new beginning, or the last seconds before the new end.
        point(
            R.id.preview_start, "Start here",
            set = { setStart(it) },
            nudge = { setStart(start + it); player.play(start, endOrLength()) },
        )
        point(
            R.id.preview_end, "End here",
            set = { setEnd(it) },
            nudge = { setEnd(endOrLength() + it); player.play((end - 3000).coerceAtLeast(start), endOrLength()) },
        )
        click(R.id.preview_download) {
            val whole = start == 0L && (end == 0L || end >= length / 1000 * 1000)
            done(if (whole) null else Clip(start, end))
        }
        // Stop when the user leaves the app.
        content.viewTreeObserver.addOnWindowFocusChangeListener { focused -> if (!focused) player.pause() }
    }

    private fun point(id: Int, label: String, set: (Long) -> Unit, nudge: (Long) -> Unit) {
        val line = view<View>(id)
        line.findViewById<TextView>(R.id.point_here).apply {
            text = label
            setOnClickListener { set(player.positionMs); refresh() }
        }
        line.findViewById<View>(R.id.point_less).setOnClickListener { nudge(-1000); refresh() }
        line.findViewById<View>(R.id.point_more).setOnClickListener { nudge(1000); refresh() }
    }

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
        val position = player.positionMs
        bar.max = length.toInt()
        bar.progress = position.toInt()
        text(R.id.preview_position, "${time(position)} / ${if (length > 0) time(length) else "…"}")
        text(R.id.preview_toggle, if (player.playing) "Pause" else "Play")
        val to = if (end > 0) end else length
        view<View>(R.id.preview_start).findViewById<TextView>(R.id.point_time).text = "Start ${time(start)}"
        view<View>(R.id.preview_end).findViewById<TextView>(R.id.point_time).text = "End ${time(to)}"
        text(R.id.preview_download, "Download ${time((to - start).coerceAtLeast(0))} of it")
    }

    private fun text(id: Int, value: String) {
        view<TextView>(id).let { if (it.text.toString() != value) it.text = value }
    }

    private fun click(id: Int, action: () -> Unit) = view<View>(id).setOnClickListener {
        action()
        refresh()
    }

    private fun <T : View> view(id: Int): T = content.findViewById(id)
}
