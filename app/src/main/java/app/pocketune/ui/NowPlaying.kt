package app.pocketune.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import app.pocketune.R
import app.pocketune.effects.Presets
import app.pocketune.library.Library
import app.pocketune.library.Playlists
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
        view<View>(R.id.song_options).setOnClickListener { Player.current?.let { showSongSheet(activity, it) } }
        command(R.id.previous, PlayerService.PREVIOUS)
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
        if (track == null) {
            screen.visibility = View.GONE
            return
        }
        view<TextView>(R.id.mini_title).text = track.title
        view<TextView>(R.id.mini_artist).text = track.artist
        view<TextView>(R.id.title).text = track.title
        view<TextView>(R.id.details).text = track.artist
        view<TextView>(R.id.playing_from).text = "Playing from ${Playlists.find(Prefs.queue)?.name ?: "Library"}"
        view<CoverView>(R.id.mini_cover).show(listOf(track))
        val cover = view<CoverView>(R.id.cover)
        cover.show(listOf(track))
        shade(cover.tint)
        val icon = if (Player.playing) R.drawable.ic_pause else R.drawable.ic_play
        view<ImageButton>(R.id.mini_toggle).setImageResource(icon)
        view<ImageButton>(R.id.toggle).setImageResource(icon)
        view<TextView>(R.id.effect).apply {
            text = "${Presets.get(track.preset).name} · ${if (track.effectOn) "On" else "Off"}"
            setBackgroundResource(if (track.effectOn) R.drawable.pill_solid else R.drawable.pill)
            val color = activity.getColor(if (track.effectOn) R.color.on_accent else R.color.text)
            setTextColor(color)
            compoundDrawablesRelative[0]?.mutate()?.setTint(color)
        }
        tint(R.id.shuffle, Player.shuffle)
        tint(R.id.repeat, Player.repeat != Repeat.OFF)
        view<ImageButton>(R.id.repeat)
            .setImageResource(if (Player.repeat == Repeat.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat)
        tick()
    }

    /** Tints the top of the player with the cover's colour, kept dark so text stays readable. */
    private fun shade(cover: Int?) {
        val base = activity.getColor(R.color.background)
        val color = cover ?: activity.getColor(R.color.card)
        fun mix(channel: (Int) -> Int) = (channel(color) * 35 + channel(base) * 65) / 100
        val top = Color.rgb(mix(Color::red), mix(Color::green), mix(Color::blue))
        screen.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, base, base))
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
