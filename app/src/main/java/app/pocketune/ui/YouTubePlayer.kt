package app.pocketune.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import app.pocketune.player.PreviewPlayer
import app.pocketune.util.mainThread
import kotlin.math.abs

/** How long after a jump the page may still report the time from before it. */
private const val SETTLE_MS = 2000L

/** YouTube's own player, embedded, so a video starts at once. [onError] when it won't play it. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class YouTubePlayer(
    context: Context,
    videoId: String,
    private val onTitle: (String) -> Unit,
    private val onError: () -> Unit,
) : PreviewPlayer {
    val view = WebView(context)
    private var released = false
    private var title = ""
    private var jumpedTo = 0L
    private var settledAt = 0L

    override var positionMs = 0L
        private set
    override var lengthMs: Long? = null
        private set
    override var playing = false
        private set

    init {
        view.settings.javaScriptEnabled = true
        view.settings.mediaPlaybackRequiresUserGesture = false
        view.addJavascriptInterface(Bridge(), "bridge")
        val page = context.assets.open("youtube_player.html").bufferedReader().use { it.readText() }
        // YouTube refuses to play for a page that doesn't say which app it is in.
        view.loadDataWithBaseURL(
            "https://${context.packageName}", page.replace("%VIDEO%", videoId), "text/html", "utf-8", null,
        )
    }

    override fun play(fromMs: Long, toMs: Long) {
        val to = if (toMs == Long.MAX_VALUE) -1.0 else toMs / 1000.0
        run("playPart(${fromMs / 1000.0}, $to)")
        jumped(fromMs)
        playing = true
    }

    override fun seek(ms: Long) {
        run("seek(${ms / 1000.0})")
        jumped(ms)
    }

    override fun pause() {
        run("pause()")
        playing = false
    }

    override fun release() {
        released = true
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }

    private fun jumped(ms: Long) {
        positionMs = ms
        jumpedTo = ms
        settledAt = SystemClock.elapsedRealtime() + SETTLE_MS
    }

    private fun report(ms: Long) {
        if (abs(ms - jumpedTo) < SETTLE_MS) settledAt = 0
        if (SystemClock.elapsedRealtime() >= settledAt) positionMs = ms
    }

    private fun run(script: String) {
        if (!released) view.evaluateJavascript(script, null)
    }

    /** Called by the page, on a thread of its own. */
    private inner class Bridge {
        @JavascriptInterface
        fun state(seconds: Double, length: Double, isPlaying: Boolean, name: String) = onMain {
            report((seconds * 1000).toLong())
            lengthMs = (length * 1000).toLong().takeIf { it > 0 }
            playing = isPlaying
            if (name.isNotEmpty() && name != title) {
                title = name
                onTitle(name)
            }
        }

        @JavascriptInterface
        fun failed() = onMain { onError() }

        private fun onMain(action: () -> Unit) {
            mainThread.post { if (!released) action() }
        }
    }
}
