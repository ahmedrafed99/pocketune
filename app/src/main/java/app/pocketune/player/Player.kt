package app.pocketune.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.PowerManager
import app.pocketune.effects.Preset
import app.pocketune.effects.Presets
import app.pocketune.library.Library
import app.pocketune.library.Track
import app.pocketune.util.Prefs
import app.pocketune.util.Signal
import app.pocketune.util.mainThread

/** The playback engine. Screens read it; commands reach it through [PlayerService]. */
object Player {
    val changed = Signal()

    private var currentFile = ""
    /** Always the library's latest details of the song. */
    val current: Track? get() = Library.find(currentFile)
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
    private val sound = SoundEffects()

    /** A preset being edited, heard in place of the song's own effect. */
    private var preview: Preset? = null

    private val effect: Preset?
        get() = preview ?: current?.takeIf { it.effectOn }?.let { Presets.get(it.preset) }

    val speed: Float get() = (effect?.speed ?: 100) / 100f

    /** Stops the song at its trimmed end. */
    private val endWatch = object : Runnable {
        override fun run() {
            val end = current?.endMs ?: 0
            if (!playing) return
            if (end > 0 && positionMs >= end) finished() else mainThread.postDelayed(this, 200)
        }
    }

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
        currentFile = Prefs.track
    }

    val positionMs: Int get() = media?.currentPosition ?: Prefs.positionMs
    val durationMs: Int get() = media?.duration ?: current?.durationMs?.toInt() ?: 0

    fun open(track: Track) {
        release()
        select(track.file)
        Prefs.positionMs = 0
        play()
    }

    fun toggle() = if (playing) pause() else play()

    fun play() {
        resumeAfterFocus = false
        if (current == null) select(Library.tracks.firstOrNull()?.file.orEmpty())
        val player = media ?: load() ?: return changed.emit()
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        player.start()
        playing = true
        applySound()
        watchEnd()
    }

    fun pause() {
        resumeAfterFocus = false
        if (playing) media?.pause()
        playing = false
        savePosition()
        changed.emit()
    }

    fun seek(ms: Int) {
        media?.seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST)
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
        media?.let { sound.apply(it, effect, playing) }
        watchEnd()
        changed.emit()
    }

    /** Swaps in a song's new file after it was trimmed. */
    fun replaced(old: Track, new: Track) {
        if (currentFile != old.file) return
        val wasPlaying = playing
        release()
        select(new.file)
        Prefs.positionMs = 0
        if (wasPlaying) play() else changed.emit()
    }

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
        if (currentFile != track.file) return
        stop()
        select("")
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

    private fun load(): MediaPlayer? {
        val track = current ?: return null
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(attributes)
            player.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK) // keeps playing with the screen off
            player.setDataSource(Library.fileOf(track).path)
            player.prepare()
            player.seekTo(maxOf(Prefs.positionMs.toLong(), track.startMs), MediaPlayer.SEEK_CLOSEST)
            player.setOnCompletionListener { finished() }
            player.also { media = it }
        } catch (e: Exception) {
            player.release()
            null
        }
    }

    private fun release() {
        mainThread.removeCallbacks(endWatch)
        sound.release()
        media?.release()
        media = null
        playing = false
    }
}
