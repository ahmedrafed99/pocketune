package app.pocketune.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Patterns
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ListView
import android.widget.PopupMenu
import android.widget.Toast
import app.pocketune.BuildConfig
import app.pocketune.R
import app.pocketune.download.DownloadQueue
import app.pocketune.download.DownloadService
import app.pocketune.download.Job
import app.pocketune.library.Library
import app.pocketune.library.Playlist
import app.pocketune.library.Playlists
import app.pocketune.library.Track
import app.pocketune.player.Player
import app.pocketune.player.PlayerService
import app.pocketune.util.Prefs
import app.pocketune.util.mainThread

class MainActivity : Activity() {
    private lateinit var list: ListView
    private lateinit var songs: SongAdapter
    private lateinit var link: EditText
    private lateinit var search: EditText
    private lateinit var playing: NowPlaying
    private val maintenance = Maintenance(this)

    private val refresh: () -> Unit = {
        songs.refresh()
        playing.refresh()
        findViewById<View>(R.id.sync_button).visibility = if (Playlists.all.isEmpty()) View.GONE else View.VISIBLE
    }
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

        list = findViewById(R.id.list)
        link = findViewById(R.id.link)
        search = findViewById(R.id.search)
        songs = SongAdapter(this)
        playing = NowPlaying(this) { maintenance.allowBackground(askedByUser = false) }
        list.adapter = songs
        list.emptyView = findViewById(R.id.empty)

        search.setText(Prefs.search)
        search.visibility = if (Prefs.search.isEmpty()) View.GONE else View.VISIBLE
        songs.query = Prefs.search
        list.setSelectionFromTop(Prefs.scrollIndex, Prefs.scrollOffset)

        wireList()
        wireHeader()
        findViewById<View>(R.id.add).setOnClickListener { addFromBox() }
        link.setOnEditorActionListener { _, _, _ -> addFromBox(); true }

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        DownloadService.resume(this)
        if (state == null) handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onStart() {
        super.onStart()
        Library.changed.add(refresh)
        Playlists.changed.add(refresh)
        DownloadQueue.changed.add(refresh)
        Player.changed.add(refresh)
        refresh()
        ticker.run()
        maintenance.checkForUpdateOnOpen()
    }

    override fun onStop() {
        Library.changed.remove(refresh)
        Playlists.changed.remove(refresh)
        DownloadQueue.changed.remove(refresh)
        Player.changed.remove(refresh)
        mainThread.removeCallbacks(ticker)
        Prefs.scrollIndex = list.firstVisiblePosition
        Prefs.scrollOffset = list.getChildAt(0)?.let { it.top - list.paddingTop } ?: 0
        Player.savePosition()
        super.onStop()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            playing.back() -> Unit
            search.visibility == View.VISIBLE -> toggleSearch()
            // Leave without destroying, so music and downloads carry on.
            else -> moveTaskToBack(true)
        }
    }

    private fun wireList() {
        list.setOnItemClickListener { _, _, position, _ ->
            when (val item = songs.getItem(position)) {
                is Track -> {
                    PlayerService.send(this, PlayerService.OPEN) { putExtra(PlayerService.FILE, item.file) }
                    maintenance.allowBackground(askedByUser = false)
                }
                is Job -> if (item.error != null) DownloadService.add(this, item.url)
            }
        }
        list.setOnItemLongClickListener { _, _, position, _ ->
            val track = songs.getItem(position) as? Track ?: return@setOnItemLongClickListener false
            AlertDialog.Builder(this)
                .setTitle(track.title)
                .setMessage("Delete this song from your phone?\n\n${details(track)}")
                .setPositiveButton("Delete") { _, _ ->
                    Player.forget(track)
                    Library.remove(track)
                }
                .setNegativeButton("Cancel", null)
                .show()
            true
        }
    }

    private fun showPlaylists() {
        val saved = Playlists.all
        val dialog = AlertDialog.Builder(this).setTitle("Saved playlists").setNegativeButton("Close", null)
        if (saved.isEmpty()) dialog.setMessage("Paste a playlist link and it will appear here.")
        else dialog.setItems(saved.map { it.name }.toTypedArray()) { _, index -> stopSyncing(saved[index]) }
        dialog.show()
    }

    private fun stopSyncing(playlist: Playlist) {
        AlertDialog.Builder(this)
            .setTitle(playlist.name)
            .setMessage("Stop syncing this playlist? Its songs stay on your phone.")
            .setPositiveButton("Stop syncing") { _, _ -> Playlists.forget(playlist.url) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun wireHeader() {
        findViewById<View>(R.id.sync_button).setOnClickListener {
            Playlists.all.forEach { DownloadService.add(this, it.url) }
            Toast.makeText(this, "Checking your playlists…", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.search_button).setOnClickListener { toggleSearch() }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable) {
                Prefs.search = s.toString()
                songs.query = s.toString()
            }
        })
        findViewById<View>(R.id.menu_button).setOnClickListener { anchor ->
            val menu = PopupMenu(this, anchor)
            val actions = listOf<Pair<String, () -> Unit>>(
                "Saved playlists" to { showPlaylists() },
                "Check for app update" to { maintenance.checkForUpdate() },
                "Update downloader" to { maintenance.updateDownloader() },
                "Allow background playback" to { maintenance.allowBackground(askedByUser = true) },
            )
            actions.forEachIndexed { index, action -> menu.menu.add(0, index, index, action.first) }
            menu.menu.add("Version ${BuildConfig.VERSION_NAME}").isEnabled = false
            menu.setOnMenuItemClickListener { actions.getOrNull(it.itemId)?.second?.invoke(); true }
            menu.show()
        }
    }

    private fun toggleSearch() {
        val show = search.visibility != View.VISIBLE
        search.visibility = if (show) View.VISIBLE else View.GONE
        val keyboard = getSystemService(InputMethodManager::class.java)
        if (show) {
            search.requestFocus()
            keyboard.showSoftInput(search, 0)
        } else {
            search.setText("")
            keyboard.hideSoftInputFromWindow(search.windowToken, 0)
        }
    }

    /** Adds what was typed, or whatever link is on the clipboard if the box is empty. */
    private fun addFromBox() {
        val typed = link.text.toString().ifBlank {
            getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        }
        if (addLink(typed)) {
            link.setText("")
            link.clearFocus()
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(link.windowToken, 0)
        }
    }

    private fun handleShare(intent: Intent) {
        if (intent.action == Intent.ACTION_SEND) addLink(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
    }

    /** Shared text often has a title around the link, so pick the link out. */
    private fun addLink(text: String): Boolean {
        val matcher = Patterns.WEB_URL.matcher(text)
        var url: String? = null
        while (url == null && matcher.find()) matcher.group().takeIf { it.startsWith("http") }?.let { url = it }
        val found = url ?: run {
            Toast.makeText(this, "Paste a link first", Toast.LENGTH_SHORT).show()
            return false
        }
        playing.open(false)
        DownloadService.add(this, found)
        return true
    }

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
