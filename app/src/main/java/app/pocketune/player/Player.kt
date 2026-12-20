@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.pocketune.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import app.pocketune.effects.Preset
import app.pocketune.effects.Presets
import app.pocketune.library.Library
import app.pocketune.library.findGroup
import app.pocketune.library.Track
import app.pocketune.util.Prefs
import app.pocketune.util.Signal
import app.pocketune.util.mainThread
import kotlin.math.pow
import androidx.media3.common.Player as Media3

/** The playback engine. Screens read it; commands reach it through [PlayerService]. Main thread only. */
object Player {
    val changed = Signal()

    private var currentFile = ""
    /** Always the library's latest details of the song. */
    val current: Track? get() = Library.find(currentFile)
    var shuffle
        get() = Prefs.shuffle
        private set(value) { Prefs.shuffle = value }
    var repeat
        get() = Repeat.entries[Prefs.repeat]
        private set(value) { Prefs.repeat = value.ordinal }

    private lateinit var app: Context
    private var media: ExoPlayer? = null
    /** The song [media] currently holds. */
    private var loaded = ""
    private val order = PlayOrder()
    private val sound = SoundEffects()

    /** A preset being edited, heard in place of the song's own effect. */
    private var preview: Preset? = null

    private val effect: Preset?
        get() = preview ?: current?.takeIf { it.effectOn }?.let { Presets.get(it.preset) }

    val speed: Float get() = (effect?.speed ?: 100) / 100f

    val playing: Boolean
        get() = media?.let {
            it.playWhenReady && it.playbackSuppressionReason == Media3.PLAYBACK_SUPPRESSION_REASON_NONE &&
                it.playbackState != Media3.STATE_IDLE && it.playbackState != Media3.STATE_ENDED
        } ?: false

    /** Stops the song at its trimmed end. */
    private val endWatch = object : Runnable {
        override fun run() {
            val end = current?.endMs ?: 0
            if (end <= 0 || !playing) return
            if (positionMs >= end) finished() else mainThread.postDelayed(this, 200)
        }
    }

    /** Follows the player, including pauses it makes itself (calls, unplugged headphones). */
    private val events = object : Media3.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Media3.STATE_ENDED) finished()
        }

        override fun onEvents(player: Media3, events: Media3.Events) {
            if (!playing) savePosition()
            watchEnd()
            changed.emit()
        }

        override fun onPlayerError(error: PlaybackException) {
            loaded = ""
            pause()
        }
    }

    fun init(context: Context) {
        app = context.applicationContext
        currentFile = Prefs.track
    }

    private val active get() = media?.takeIf { loaded.isNotEmpty() && loaded == currentFile }

    val positionMs: Int get() = active?.currentPosition?.toInt() ?: Prefs.positionMs
    val durationMs: Int
        get() = active?.duration?.takeIf { it != C.TIME_UNSET }?.toInt() ?: current?.durationMs?.toInt() ?: 0

    fun open(track: Track) {
        loaded = ""
        select(track.file)
        Prefs.positionMs = 0
        play()
    }

    fun toggle() = if (playing) pause() else play()

    fun play() {
        if (current == null) select(Library.tracks.firstOrNull()?.file.orEmpty())
        val player = load() ?: return changed.emit()
        applySound()
        player.play()
    }

    fun pause() {
        media?.pause()
        savePosition()
        changed.emit()
    }

    fun seek(ms: Int) {
        active?.seekTo(ms.toLong())
        Prefs.positionMs = ms
        changed.emit()
    }

    fun next() = skip(1, wrap = true)

    /** Restarts the song if it is past the first seconds, like most players. */
    fun previous() = if (positionMs - startMs > 3000) seek(startMs) else skip(-1, wrap = true)

    fun preview(preset: Preset?) {
        preview = preset
        applySound()
    }

    /** Call after the song's effect or trim points change. */
    fun applySound() {
        sound.apply(effect)
        media?.let { allowOffload(it, effect?.changesNothing != false) }
        val pitch = 2f.pow((effect?.pitch ?: 0) / 12f)
        media?.playbackParameters = PlaybackParameters(speed, pitch)
        watchEnd()
        changed.emit()
    }

    /**
     * Offload hands decoding to the phone's audio chip, which saves battery with the screen off.
     * It skips [sound], so it is only allowed while there is no effect to hear.
     */
    private fun allowOffload(player: ExoPlayer, allowed: Boolean) {
        val mode = if (allowed) AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        else AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(AudioOffloadPreferences.Builder().setAudioOffloadMode(mode).build())
            .build()
    }

    /** Swaps in a song's new file after it was trimmed. */
    fun replaced(old: Track, new: Track) {
        if (currentFile != old.file) return
        val wasPlaying = playing
        media?.pause()
        loaded = ""
        select(new.file)
        Prefs.positionMs = 0
        if (wasPlaying) play() else changed.emit()
    }

    fun toggleShuffle() {
        shuffle = !shuffle
        order.reshuffle()
        changed.emit()
    }

    /** Plays a playlist or an artist (or the library when [queue] is empty) from the top, or shuffled. */
    fun playAll(queue: String, shuffled: Boolean) {
        Prefs.queue = queue
        shuffle = shuffled
        order.reshuffle()
        val files = filesOf(queue)
        val first = if (shuffled) files.randomOrNull() else files.firstOrNull()
        first?.let { Library.find(it) }?.let { open(it) }
    }

    private fun filesOf(queue: String) = (findGroup(queue)?.tracks ?: Library.tracks).map { it.file }

    /** What next and previous move through. A song outside its playlist falls back to the library. */
    private fun queueFiles() = filesOf(Prefs.queue).takeIf { currentFile in it } ?: filesOf("")

    fun cycleRepeat() {
        repeat = Repeat.entries[(repeat.ordinal + 1) % Repeat.entries.size]
        changed.emit()
    }

    /** Called after a song is deleted. */
    fun forget(track: Track) {
        if (currentFile != track.file) return
        stop()
        select("")
        Prefs.positionMs = 0
        changed.emit()
    }

    fun stop() {
        savePosition()
        mainThread.removeCallbacks(endWatch)
        media?.release()
        media = null
        loaded = ""
        changed.emit()
    }

    fun savePosition() {
        active?.let { Prefs.positionMs = it.currentPosition.toInt() }
    }

    private fun skip(by: Int, wrap: Boolean) {
        val file = order.step(queueFiles(), current?.file, by, shuffle, wrap)
        val track = file?.let { Library.find(it) }
        if (track != null) open(track) else {
            pause()
            seek(startMs)
        }
    }

    private val startMs get() = current?.startMs?.toInt() ?: 0

    private fun select(file: String) {
        currentFile = file
        Prefs.track = file
    }

    private fun watchEnd() {
        mainThread.removeCallbacks(endWatch)
        endWatch.run()
    }

    private fun finished() {
        Prefs.positionMs = 0
        val track = current
        if (repeat == Repeat.ONE && track != null) open(track) else skip(1, wrap = repeat == Repeat.ALL)
    }

    private fun load(): ExoPlayer? {
        val track = current ?: return null
        val player = media ?: create().also { media = it }
        if (loaded != track.file) {
            val start = maxOf(Prefs.positionMs.toLong(), track.startMs)
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(Library.fileOf(track))), start)
            player.prepare()
            loaded = track.file
        }
        return player
    }

    private fun create(): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(app) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(sound)).build()
        }
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        return ExoPlayer.Builder(app, renderers)
            .setAudioAttributes(attributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL) // keeps playing with the screen off
            .build()
            .also { it.addListener(events) }
    }
}
