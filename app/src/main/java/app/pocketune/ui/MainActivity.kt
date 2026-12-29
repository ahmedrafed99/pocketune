package app.pocketune.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.widget.Toast
import app.pocketune.R
import app.pocketune.download.Clip
import app.pocketune.download.DownloadQueue
import app.pocketune.download.DownloadService
import app.pocketune.download.Link
import app.pocketune.library.Library
import app.pocketune.library.Playlists
import app.pocketune.library.SyncedLinks
import app.pocketune.player.Player
import app.pocketune.remote.Confirmations
import app.pocketune.remote.Presence
import app.pocketune.remote.RemoteAccess
import app.pocketune.remote.Screen
import app.pocketune.ui.stage.StageDirector
import app.pocketune.util.mainThread

class MainActivity : Activity() {
    private lateinit var library: LibraryScreen
    private lateinit var playing: NowPlaying
    private lateinit var claude: PresenceOverlay
    private lateinit var stage: StageDirector
    private val maintenance = Maintenance(this)
    private val imports = FileImport(this) {
        playing.open(false)
        library.showSongs()
    }
    private val prompt = ConfirmationPrompt(this)
    private val ask: () -> Unit = { prompt.show() }

    private val showClaude: () -> Unit = { claude.refresh() }

    private val refresh: () -> Unit = {
        library.refresh()
        playing.refresh()
    }
    private val changes = listOf(Library.changed, Playlists.changed, SyncedLinks.changed, DownloadQueue.changed, Player.changed)
    private val ticker = object : Runnable {
        override fun run() {
            if (Player.playing) playing.tick()
            mainThread.postDelayed(this, 500)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.main)
        fitSystemBars()

        val onPlay = { maintenance.allowBackground(askedByUser = false) }
        library = LibraryScreen(this, onPlay) { playing.open(true) }
        playing = NowPlaying(this, onPlay)
        claude = PresenceOverlay(this)
        stage = StageDirector(this)

        click(R.id.add_button) { showAddSheet(this, ::addLink, imports::pick) }
        click(R.id.menu_button) { showSettingsSheet(this, maintenance) }
        click(R.id.sync_button) {
            SyncedLinks.all.forEach { DownloadService.add(this, it.url) }
            Toast.makeText(this, "Checking your playlists…", Toast.LENGTH_SHORT).show()
        }

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        if (state == null) handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onStart() {
        super.onStart()
        changes.forEach { it.add(refresh) }
        refresh()
        ticker.run()
        DownloadService.resume(this)
        RemoteAccess.resume(this)
        Confirmations.changed.add(ask)
        prompt.show()
        Presence.changed.add(showClaude)
        claude.refresh()
        stage.start()
        Screen.shown(this)
        maintenance.checkForUpdateOnOpen()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (::stage.isInitialized && !stage.isOpen) stage.touched()
    }

    override fun onStop() {
        changes.forEach { it.remove(refresh) }
        Confirmations.changed.remove(ask)
        Presence.changed.remove(showClaude)
        stage.stop()
        Screen.hidden()
        mainThread.removeCallbacks(ticker)
        library.saveScroll()
        library.closeMenu()
        Player.savePosition()
        super.onStop()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) = imports.picked(request, result, data)

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Leave without destroying, so music and downloads carry on.
        if (!playing.back() && !library.back()) moveTaskToBack(true)
    }

    private fun handleShare(intent: Intent) {
        if (intent.action == Intent.ACTION_SEND) addLink(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
    }

    private fun addLink(text: String, clip: Clip? = null): Boolean {
        val found = linkIn(this, text, part = clip != null) ?: return false
        playing.open(false)
        library.showSongs()
        DownloadService.add(this, Link(found, clip).key)
        return true
    }

    private fun click(id: Int, action: () -> Unit) = findViewById<View>(id).setOnClickListener { action() }

    @Suppress("DEPRECATION")
    private fun fitSystemBars() {
        findViewById<View>(R.id.root).setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            } else {
                view.setPadding(
                    insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom,
                )
            }
            insets
        }
    }
}
