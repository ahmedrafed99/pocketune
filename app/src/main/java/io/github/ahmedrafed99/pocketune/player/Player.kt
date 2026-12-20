package io.github.ahmedrafed99.pocketune.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.PowerManager
import io.github.ahmedrafed99.pocketune.library.Library
import io.github.ahmedrafed99.pocketune.library.Track
import io.github.ahmedrafed99.pocketune.util.Prefs
import io.github.ahmedrafed99.pocketune.util.Signal

/** The playback engine. Screens read it; commands reach it through [PlayerService]. */
object Player {
    val changed = Signal()

    var current: Track? = null
        private set
    var playing = false
        private set
    var shuffle
        get() = Prefs.shuffle
        private set(value) { Prefs.shuffle = value }
    var repeat
        get() = Repeat.entries[Prefs.repeat]
        private set(value) { Prefs.repeat = value.ordinal }

    private lateinit var app: Context
    private var media: MediaPlayer? = null
    private var resumeAfterFocus = false
    private val order = PlayOrder()

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> if (resumeAfterFocus) play()
                AudioManager.AUDIOFOCUS_LOSS -> pause()
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    val wasPlaying = playing
                    pause()
                    resumeAfterFocus = wasPlaying
                }
            }
        }
        .build()

    private val audio get() = app.getSystemService(AudioManager::class.java)

    fun init(context: Context) {
        app = context.applicationContext
        current = Library.find(Prefs.track)
    }

    val positionMs: Int get() = media?.currentPosition ?: Prefs.positionMs
    val durationMs: Int get() = media?.duration ?: current?.durationMs?.toInt() ?: 0

    fun open(track: Track) {
        release()
        current = track
        Prefs.track = track.file
        Prefs.positionMs = 0
        play()
    }

    fun toggle() = if (playing) pause() else play()

    fun play() {
        resumeAfterFocus = false
        if (current == null) current = Library.tracks.firstOrNull()
        val player = media ?: load() ?: return changed.emit()
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        player.start()
        playing = true
        changed.emit()
    }

    fun pause() {
        resumeAfterFocus = false
        if (playing) media?.pause()
        playing = false
        savePosition()
        changed.emit()
    }

    fun seek(ms: Int) {
        media?.seekTo(ms)
        Prefs.positionMs = ms
        changed.emit()
    }

    fun next() = skip(1, wrap = true)

    /** Restarts the song if it is past the first seconds, like most players. */
    fun previous() = if (positionMs > 3000) seek(0) else skip(-1, wrap = true)

    fun toggleShuffle() {
        shuffle = !shuffle
        order.reshuffle()
        changed.emit()
    }

    fun cycleRepeat() {
        repeat = Repeat.entries[(repeat.ordinal + 1) % Repeat.entries.size]
        changed.emit()
    }

    /** Called after a song is deleted. */
    fun forget(track: Track) {
        if (current?.file != track.file) return
        stop()
        current = null
        Prefs.track = ""
        Prefs.positionMs = 0
        changed.emit()
    }

    fun stop() {
        savePosition()
        release()
        audio.abandonAudioFocusRequest(focus)
        changed.emit()
    }

    fun savePosition() {
        media?.let { Prefs.positionMs = it.currentPosition }
    }

    private fun skip(by: Int, wrap: Boolean) {
        val file = order.step(Library.tracks.map { it.file }, current?.file, by, shuffle, wrap)
        val track = file?.let { Library.find(it) }
        if (track != null) open(track) else {
            pause()
            seek(0)
        }
    }

    private fun load(): MediaPlayer? {
        val track = current ?: return null
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(attributes)
            player.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK) // keeps playing with the screen off
            player.setDataSource(Library.fileOf(track).path)
            player.prepare()
            player.seekTo(Prefs.positionMs)
            player.setOnCompletionListener {
                Prefs.positionMs = 0
                if (repeat == Repeat.ONE) open(track) else skip(1, wrap = repeat == Repeat.ALL)
            }
            player.also { media = it }
        } catch (e: Exception) {
            player.release()
            null
        }
    }

    private fun release() {
        media?.release()
        media = null
        playing = false
    }
}
