package app.pocketune.remote

import android.content.Context
import app.pocketune.library.Library
import app.pocketune.library.Playlist
import app.pocketune.library.PlaylistDeletion
import app.pocketune.library.Playlists
import app.pocketune.library.TO_DELETE
import app.pocketune.library.Tag
import app.pocketune.library.Track
import app.pocketune.library.tagged
import org.json.JSONArray
import org.json.JSONObject

private val PLAYLIST = Param("playlist_id", "From list_playlists")
private val SONGS = Param("song_ids", "From list_songs", list = true)

private fun playlist(args: JSONObject) =
    requireNotNull(Playlists.find(args.getString("playlist_id"))) { "No such playlist" }

private fun song(id: String): Track = requireNotNull(Library.find(id)) { "No such song: $id" }

private fun songs(args: JSONObject) = args.strings("song_ids").map { song(it).file }

private fun describe(track: Track) = JSONObject()
    .put("song_id", track.file).put("title", track.title)
    .put("artist", track.artist).put("seconds", track.durationMs / 1000)
    .also { song -> track.tags.forEach { (tag, value) -> song.put(tag.key, value) } }

private val TAGS = Tag.entries.map { Param(it.key, "Such as ${it.example}. Empty removes it.", required = false) }

private fun describe(playlist: Playlist) = JSONObject()
    .put("playlist_id", playlist.id).put("name", playlist.name)
    .put("synced", playlist.link.isNotEmpty())
    .put("song_ids", JSONArray(playlist.tracks.map { it.file }))

private fun name(args: JSONObject) =
    args.getString("name").trim().also { require(it.isNotEmpty()) { "The name is empty" } }

/** Songs and playlists. Songs are never deleted directly: see delete_playlist. */
fun libraryTools(context: Context) = listOf(
    Tool("list_songs", "Every song on the phone, newest first.", mood = Mood.THINKING) {
        onMain { JSONArray(Library.tracks.map(::describe)) }
    },
    Tool(
        "tag_songs",
        "Set the tags of songs; all the songs given get the same values. Tags left out stay as they are. " +
            "Reuse the values list_songs already shows, so songs group together.",
        listOf(SONGS) + TAGS, Mood.TIDYING,
    ) { args ->
        val changes = Tag.entries.filter { args.has(it.key) }.associateWith { args.getString(it.key) }
        require(changes.isNotEmpty()) { "No tags given" }
        onMain {
            Library.update(args.strings("song_ids").map { song(it).tagged(changes) })
            "Tagged."
        }
    },
    Tool(
        "rename_song", "Change a song's title and artist.",
        listOf(Param("song_id", "From list_songs"), Param("title", "New title"), Param("artist", "New artist", required = false)),
        Mood.TIDYING,
    ) { args ->
        onMain {
            val track = song(args.getString("song_id"))
            val title = args.getString("title").trim()
            require(title.isNotEmpty()) { "The title is empty" }
            Library.update(track.copy(title = title, artist = args.optString("artist", track.artist).trim()))
            "Renamed."
        }
    },
    Tool("list_playlists", "The user's playlists and the songs in them.", mood = Mood.THINKING) {
        onMain { JSONArray(Playlists.all.map(::describe)) }
    },
    Tool("create_playlist", "Make an empty playlist.", listOf(Param("name", "Its name")), Mood.TIDYING) {
        onMain { describe(Playlists.create(name(it))) }
    },
    Tool("rename_playlist", "Rename a playlist.", listOf(PLAYLIST, Param("name", "New name")), Mood.TIDYING) {
        onMain {
            Playlists.rename(playlist(it).id, name(it))
            "Renamed."
        }
    },
    Tool("add_to_playlist", "Put songs in a playlist.", listOf(PLAYLIST, SONGS), Mood.TIDYING) {
        onMain {
            val id = playlist(it).id
            Playlists.add(id, songs(it))
            describe(playlist(it))
        }
    },
    Tool("remove_from_playlist", "Take songs out of a playlist. They stay on the phone.", listOf(PLAYLIST, SONGS), Mood.TIDYING) {
        onMain {
            Playlists.take(playlist(it).id, songs(it))
            describe(playlist(it))
        }
    },
    Tool(
        "delete_playlist",
        "Ask to delete a playlist; the user must confirm on the phone, then check confirmation_status. " +
            "Songs stay, except for a playlist named \"$TO_DELETE\": its songs are deleted from the phone too. " +
            "That is the only way to delete songs, so to delete some, put them in that playlist and delete it.",
        listOf(PLAYLIST), Mood.TIDYING,
    ) {
        onMain {
            val deletion = PlaylistDeletion(playlist(it))
            val request = Confirmations.ask(context, deletion.title, deletion.message, deletion::run)
            JSONObject().put("confirmation_id", request.id).put("status", request.state)
        }
    },
    Tool(
        "confirmation_status", "Whether the user has answered a request on the phone.",
        listOf(Param("confirmation_id", "From delete_playlist")),
    ) {
        onMain { requireNotNull(Confirmations.find(it.getString("confirmation_id"))) { "No such request" }.state }
    },
)
