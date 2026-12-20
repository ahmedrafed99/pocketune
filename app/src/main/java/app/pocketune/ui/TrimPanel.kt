package app.pocketune.ui

import android.app.Activity
import android.app.AlertDialog
import android.view.View
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import app.pocketune.R
import app.pocketune.library.Library
import app.pocketune.library.Track
import app.pocketune.library.Trimmer
import app.pocketune.player.Player
import app.pocketune.player.PlayerService
import app.pocketune.util.mainThread
import kotlin.concurrent.thread

/** Pick a start and end, then skip the rest, save a copy, or replace the song. */
class TrimPanel(private val activity: Activity) {
    private val panel = view<View>(R.id.trim)
    private val startBar = view<SeekBar>(R.id.start)
    private val endBar = view<SeekBar>(R.id.end)
    private var song = ""
    private var length = 0

    val isOpen get() = panel.visibility == View.VISIBLE

    init {
        startBar.onChange { set(start = it) }
        endBar.onChange { set(end = it) }
        click(R.id.start_here) { set(start = Player.positionMs) }
        click(R.id.end_here) { set(end = Player.positionMs) }
        click(R.id.trim_done) { close() }
        click(R.id.trim_play) {
            // Preview with these points without keeping them yet.
            PlayerService.send(activity, PlayerService.SEEK) { putExtra(PlayerService.POSITION, startBar.progress) }
            if (!Player.playing) PlayerService.send(activity, PlayerService.TOGGLE)
        }
        click(R.id.trim_skip) { keep(startBar.progress, endBar.progress) }
        click(R.id.trim_restore) { keep(0, length) }
        click(R.id.trim_new) { cut(replace = false) }
        click(R.id.trim_replace) {
            AlertDialog.Builder(activity)
                .setTitle("Replace this song?")
                .setMessage("The parts you trimmed off are deleted for good.")
                .setPositiveButton("Replace") { _, _ -> cut(replace = true) }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    fun open() {
        val track = Player.current ?: return
        song = track.file
        length = Player.durationMs.takeIf { it > 0 } ?: track.durationMs.toInt()
        startBar.max = length
        endBar.max = length
        panel.visibility = View.VISIBLE
        panel.scrollTo(0, 0)
        startBar.progress = track.startMs.toInt()
        endBar.progress = if (track.endMs > 0) track.endMs.toInt() else length
        set()
        tick()
    }

    fun close() {
        panel.visibility = View.GONE
    }

    fun tick() {
        if (!isOpen) return
        val now = time(Player.positionMs.toLong())
        view<Button>(R.id.start_here).text = "Set start to where it is now ($now)"
        view<Button>(R.id.end_here).text = "Set end to where it is now ($now)"
    }

    /** Moves a point, keeping at least a second between start and end. */
    private fun set(start: Int = startBar.progress, end: Int = endBar.progress) {
        startBar.progress = start.coerceIn(0, (end - 1000).coerceAtLeast(0))
        endBar.progress = end.coerceIn((startBar.progress + 1000).coerceAtMost(length), length)
        view<TextView>(R.id.start_label).text = "Start: ${time(startBar.progress.toLong())}"
        view<TextView>(R.id.end_label).text = "End: ${time(endBar.progress.toLong())}"
    }

    /** The song as trimmed by the sliders, or null if it is gone. */
    private fun trimmed(start: Int, end: Int): Track? =
        Library.find(song)?.copy(startMs = start.toLong(), endMs = if (end >= length) 0 else end.toLong())

    private fun keep(start: Int, end: Int) {
        trimmed(start, end)?.let {
            Library.update(it)
            Player.applySound()
        }
        close()
    }

    private fun cut(replace: Boolean) {
        val original = Library.find(song) ?: return close()
        val wanted = trimmed(startBar.progress, endBar.progress) ?: return close()
        close()
        toast("Saving…")
        thread {
            val result = runCatching { Trimmer.cut(wanted) }
            mainThread.post {
                result.onSuccess { copy ->
                    if (replace) {
                        Library.replace(original, copy)
                        Player.replaced(original, copy)
                    } else {
                        Library.add(copy.copy(title = "${copy.title} (trimmed)"))
                    }
                    toast("Saved")
                }.onFailure { toast("This song's format can't be cut on this phone. \"Skip only\" still works.") }
            }
        }
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()

    private fun click(id: Int, action: () -> Unit) = view<View>(id).setOnClickListener { action() }

    private fun <T : View> view(id: Int): T = activity.findViewById(id)
}
