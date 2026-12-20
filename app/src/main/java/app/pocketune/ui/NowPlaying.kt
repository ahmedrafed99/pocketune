package app.pocketune.ui

import android.app.Activity
import android.content.res.ColorStateList
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import app.pocketune.R
import app.pocketune.effects.Presets
import app.pocketune.library.Library
import app.pocketune.player.Player
import app.pocketune.player.PlayerService
import app.pocketune.player.Repeat
import app.pocketune.util.Prefs

/** The bottom bar and the full player screen. */
class NowPlaying(private val activity: Activity, private val onPlay: () -> Unit) {
    private val mini = view<View>(R.id.mini)
    private val screen = view<View>(R.id.player)
    private val miniProgress = view<ProgressBar>(R.id.mini_progress)
    private val seek = view<SeekBar>(R.id.seek)
    private var dragging = false
    private val trim = TrimPanel(activity)
    private val effects = EffectPanel(activity) { trim.open() }

    val isOpen get() = screen.visibility == View.VISIBLE

    /** Closes whatever is on top. Returns false if nothing was open. */
    fun back(): Boolean {
        when {
            trim.isOpen -> trim.close()
            effects.isOpen -> effects.close()
            isOpen -> open(false)
            else -> return false
        }
        return true
    }

    init {
        mini.setOnClickListener { open(true) }
        view<View>(R.id.close).setOnClickListener { open(false) }
        listOf(R.id.mini_previous, R.id.previous).forEach { command(it, PlayerService.PREVIOUS) }
        listOf(R.id.mini_toggle, R.id.toggle).forEach { command(it, PlayerService.TOGGLE) }
        listOf(R.id.mini_next, R.id.next).forEach { command(it, PlayerService.NEXT) }
        view<View>(R.id.effect).setOnClickListener {
            Player.current?.let { track ->
                Library.update(track.copy(effectOn = !track.effectOn))
                Player.applySound()
            }
        }
        view<View>(R.id.effect_options).setOnClickListener { effects.open() }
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
        view<Button>(R.id.effect).apply {
            val state = if (track.effectOn) "On" else "Off · tap to turn on"
            text = "${Presets.get(track.preset).name}\n$state"
            backgroundTintList = if (track.effectOn) ColorStateList.valueOf(activity.getColor(R.color.accent)) else null
            setTextColor(activity.getColor(if (track.effectOn) R.color.background else R.color.text))
        }
        view<ImageButton>(R.id.effect_options)
            .setColorFilter(activity.getColor(if (track.effectOn) R.color.background else R.color.text))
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
        trim.tick()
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
