package app.pocketune.ui

import app.pocketune.R
import app.pocketune.util.Prefs

/** The main screen's tabs. The position here is what gets saved. */
enum class Tab(val view: Int) {
    SONGS(R.id.tab_songs),
    PLAYLISTS(R.id.tab_playlists),
    ARTISTS(R.id.tab_artists),
    TAGS(R.id.tab_tags);

    companion object {
        var current: Tab
            get() = entries.getOrElse(Prefs.tab) { SONGS }
            set(value) {
                Prefs.tab = value.ordinal
            }
    }
}
