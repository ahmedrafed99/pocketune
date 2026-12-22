package app.pocketune.ui

import android.app.Activity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import app.pocketune.R
import app.pocketune.download.DownloadService
import app.pocketune.download.Job
import app.pocketune.library.Artists
import app.pocketune.library.Group
import app.pocketune.library.PlayCounts
import app.pocketune.library.Playlist
import app.pocketune.library.Playlists
import app.pocketune.library.SyncedLinks
import app.pocketune.library.Tags
import app.pocketune.library.Track
import app.pocketune.player.PlayerService
import app.pocketune.util.Prefs

/** The main screen: the Songs, Playlists, Artists and Tags tabs, search, and the list. */
class LibraryScreen(private val activity: Activity, private val onPlay: () -> Unit) {
    private val list = view<ListView>(R.id.list)
    private val search = view<EditText>(R.id.search)
    private val adapter = SongAdapter(activity)

    init {
        list.adapter = adapter
        list.itemsCanFocus = true
        adapter.onSearching = {
            // Posted: focus can change in the middle of a layout.
            list.post {
                makeRoom()
                if (adapter.searching) list.setSelection(adapter.panelPosition)
            }
        }
        list.emptyView = view(R.id.empty)

        search.setText(Prefs.search)
        search.visibility = if (Prefs.search.isEmpty()) View.GONE else View.VISIBLE
        adapter.query = Prefs.search
        search.addTextChangedListener(afterTyping {
            Prefs.search = it
            adapter.query = it
        })

        Tab.entries.forEach { tab -> click(tab.view) { showTab(tab) } }
        click(R.id.back_button) { openGroup("") }
        click(R.id.search_button) { toggleSearch() }
        click(R.id.play_all) { playAll(shuffled = false) }
        click(R.id.shuffle_all) { playAll(shuffled = true) }
        list.setOnItemClickListener { _, _, position, _ -> tap(adapter.getItem(position)) }
        list.setOnItemLongClickListener { _, _, position, _ -> hold(adapter.getItem(position)) }

        refresh()
        list.setSelectionFromTop(Prefs.scrollIndex, Prefs.scrollOffset)
    }

    fun refresh() {
        adapter.refresh()
        makeRoom()
        val tab = Tab.current
        val open = adapter.open
        val songs = adapter.songs

        view<TextView>(R.id.heading).apply {
            text = open?.name ?: "Library"
            // An open group's name shares the line with the back button, so it gets less room.
            textSize = if (open == null) 28f else 22f
            setPaddingRelative(context.dp(if (open == null) 22 else 4), 0, 0, 0)
        }
        view<View>(R.id.add_button).visibility = shownIf(open == null)
        view<View>(R.id.back_button).visibility = shownIf(open != null)
        view<View>(R.id.sync_button).visibility = shownIf(SyncedLinks.all.isNotEmpty() && open == null)
        view<View>(R.id.tabs).visibility = shownIf(open == null)
        Tab.entries.forEach { mark(it.view, it == tab) }
        view<TextView>(R.id.count).text = when {
            open != null || tab == Tab.SONGS -> "${songCount(songs.size)}, ${songs.sumOf { it.durationMs } / 60_000} min"
            tab == Tab.PLAYLISTS -> counted(Playlists.all.size, "playlist")
            tab == Tab.ARTISTS -> counted(Artists.all.size, "artist")
            else -> counted(Tags.all.size, "tag")
        }
        view<View>(R.id.play_actions).visibility = shownIf(songs.isNotEmpty())
        view<TextView>(R.id.empty).text = when {
            Prefs.search.isNotEmpty() -> "Nothing matches your search."
            open != null -> "This playlist is empty.\nPress and hold a song to add it."
            tab == Tab.ARTISTS -> "No artists yet.\nThey appear as you save songs."
            tab == Tab.TAGS -> "No tags yet.\nPress and hold a song to add some, or ask Claude."
            else -> "No songs yet.\nShare a video to Pocketune, or tap + above."
        }
    }

    fun saveScroll() {
        Prefs.scrollIndex = list.firstVisiblePosition
        Prefs.scrollOffset = list.getChildAt(0)?.let { it.top - list.paddingTop } ?: 0
    }

    /** Closes a song's panel, search or an open playlist, artist or tag. Returns false if there was nothing to close. */
    fun back(): Boolean {
        when {
            adapter.opened != null -> closePanel()
            search.visibility == View.VISIBLE -> toggleSearch()
            adapter.open != null -> openGroup("")
            else -> return false
        }
        return true
    }

    /** New downloads show up on the Songs tab. */
    fun showSongs() = showTab(Tab.SONGS)

    private fun showTab(tab: Tab) {
        Tab.current = tab
        openGroup("")
    }

    private fun openGroup(id: String) {
        Prefs.openGroup = id
        adapter.openPanel(null)
        refresh()
        list.setSelection(0)
    }

    /** Counts a play of the open playlist (artists and tags aren't counted). */
    private fun countOpenPlaylist() = (adapter.open as? Playlist)?.let { PlayCounts.played(it) }

    private fun playAll(shuffled: Boolean) {
        countOpenPlaylist()
        PlayerService.send(activity, PlayerService.PLAY_ALL) {
            putExtra(PlayerService.QUEUE, adapter.open?.id.orEmpty())
            putExtra(PlayerService.SHUFFLE, shuffled)
        }
        onPlay()
    }

    /** Typing needs the room the keyboard takes, so what surrounds the list makes way. */
    private fun makeRoom() {
        view<View>(R.id.list_header).visibility = shownIf(!adapter.searching)
        view<View>(R.id.dock).visibility = shownIf(!adapter.searching)
    }

    private fun closePanel() {
        activity.hideKeyboard(list)
        adapter.openPanel(null)
        makeRoom()
    }

    private fun tap(item: Any) {
        // While a panel is open, a tap elsewhere only closes it.
        if (adapter.opened != null) return closePanel()
        when (item) {
            is Track -> {
                PlayCounts.played(item)
                countOpenPlaylist()
                PlayerService.send(activity, PlayerService.OPEN) {
                    putExtra(PlayerService.FILE, item.file)
                    putExtra(PlayerService.QUEUE, adapter.open?.id.orEmpty())
                }
                onPlay()
            }
            is Group -> openGroup(item.id)
            is NewPlaylist -> askName(activity, "New playlist") { Playlists.create(it) }
            is Job -> when {
                item.error != null -> DownloadService.add(activity, item.url)
                item.waitingForWifi -> DownloadService.downloadNow(activity, item.url)
            }
        }
    }

    private fun hold(item: Any): Boolean {
        when (item) {
            is Track -> if (item.file == adapter.opened) closePanel() else {
                adapter.openPanel(item.file)
                makeRoom()
                // Brings the panel into view without pushing its song off the top.
                list.post { list.smoothScrollToPosition(adapter.panelPosition, adapter.panelPosition - 1) }
            }
            is Playlist -> showPlaylistSheet(activity, item)
            else -> return false
        }
        return true
    }

    private fun toggleSearch() {
        val show = search.visibility != View.VISIBLE
        search.visibility = shownIf(show)
        if (show) {
            search.requestFocus()
            activity.getSystemService(InputMethodManager::class.java).showSoftInput(search, 0)
        } else {
            search.setText("")
            activity.hideKeyboard(search)
        }
    }

    private fun mark(tab: Int, selected: Boolean) = view<TextView>(tab).run {
        setTextColor(context.getColor(if (selected) R.color.text else R.color.mute))
        isSelected = selected
    }

    private fun shownIf(shown: Boolean) = if (shown) View.VISIBLE else View.GONE

    private fun click(id: Int, action: () -> Unit) = view<View>(id).setOnClickListener { action() }

    private fun <T : View> view(id: Int): T = activity.findViewById(id)
}
