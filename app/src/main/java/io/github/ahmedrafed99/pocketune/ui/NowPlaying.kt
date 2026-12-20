package io.github.ahmedrafed99.pocketune.ui

import android.app.Activity
import android.view.View
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import io.github.ahmedrafed99.pocketune.R
import io.github.ahmedrafed99.pocketune.player.Player
import io.github.ahmedrafed99.pocketune.player.PlayerService
import io.github.ahmedrafed99.pocketune.player.Repeat
import io.github.ahmedrafed99.pocketune.util.Prefs

/** The bottom bar and the full player screen. */
class NowPlaying(private val activity: Activity, private val onPlay: () -> Unit) {
    private val mini = view<View>(R.id.mini)
    private val screen = view<View>(R.id.player)
    private val miniProgress = view<ProgressBar>(R.id.mini_progress)
    private val seek = view<SeekBar>(R.id.seek)
    private var dragging = false

    val isOpen get() = screen.visibility == View.VISIBLE

    init {
        mini.setOnClickListener { open(true) }
        view<View>(R.id.close).setOnClickListener { open(false) }
        listOf(R.id.mini_previous, R.id.previous).forEach { command(it, PlayerService.PREVIOUS) }
        listOf(R.id.mini_toggle, R.id.toggle).forEach { command(it, PlayerService.TOGGLE) }
        listOf(R.id.mini_next, R.id.next).forEach { command(it, PlayerService.NEXT) }
        view<View>(R.id.shuffle).setOnClickListener { Player.toggleShuffle() }
        view<View>(R.id.repeat).setOnClickListener { Player.cycleRepeat() }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(bar: SeekBar) { dragging = true }
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser) view<TextView>(R.id.elapsed).text = time(value.toLong())
            }
            override fun onStopTrackingTouch(bar: SeekBar) {
                dragging = false
                PlayerService.send(activity, PlayerService.SEEK) { putExtra(PlayerService.POSITION, bar.progress) }
            }
        })
        open(Prefs.playerOpen)
    }

    fun open(show: Boolean) {
        Prefs.playerOpen = show
        screen.visibility = if (show && Player.current != null) View.VISIBLE else View.GONE
    }

    fun refresh() {
        val track = Player.current
        mini.visibility = if (track == null) View.GONE else View.VISIBLE
        miniProgress.visibility = mini.visibility
        if (track == null) {
            screen.visibility = View.GONE
            return
        }
        view<TextView>(R.id.mini_title).text = track.title
        view<TextView>(R.id.mini_artist).text = track.artist
        view<TextView>(R.id.title).text = track.title
        view<TextView>(R.id.details).text = details(track)
        val icon = if (Player.playing) R.drawable.ic_pause else R.drawable.ic_play
        view<ImageButton>(R.id.mini_toggle).setImageResource(icon)
        view<ImageButton>(R.id.toggle).setImageResource(icon)
        tint(R.id.shuffle, Player.shuffle)
        tint(R.id.repeat, Player.repeat != Repeat.OFF)
        view<ImageButton>(R.id.repeat)
            .setImageResource(if (Player.repeat == Repeat.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat)
        tick()
    }

    /** Updates just the position, a few times a second while visible. */
    fun tick() {
        val duration = Player.durationMs.coerceAtLeast(1)
        val position = Player.positionMs
        miniProgress.max = duration
        miniProgress.progress = position
        seek.max = duration
        if (dragging) return
        seek.progress = position
        view<TextView>(R.id.elapsed).text = time(position.toLong())
        view<TextView>(R.id.total).text = time(duration.toLong())
    }

    private fun command(id: Int, action: String) = view<View>(id).setOnClickListener {
        PlayerService.send(activity, action)
        onPlay()
    }

    private fun tint(id: Int, active: Boolean) =
        view<ImageButton>(id).setColorFilter(activity.getColor(if (active) R.color.accent else R.color.mute))

    private fun <T : View> view(id: Int): T = activity.findViewById(id)
}
