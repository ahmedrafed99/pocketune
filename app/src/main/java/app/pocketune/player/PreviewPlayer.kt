package app.pocketune.player

/** Something that plays a link so the part to keep can be picked. Main thread only; [release] it when done. */
interface PreviewPlayer {
    val positionMs: Long

    /** Null until the player has said how long the link is. */
    val lengthMs: Long?

    val playing: Boolean

    /** Plays from [fromMs], pausing at [toMs]. */
    fun play(fromMs: Long = positionMs, toMs: Long = Long.MAX_VALUE)

    fun seek(ms: Long)

    fun pause()

    /** Call often while playing. */
    fun tick() {}

    fun release()
}
