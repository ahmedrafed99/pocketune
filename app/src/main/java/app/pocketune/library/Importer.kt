package app.pocketune.library

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import app.pocketune.media.AudioOnly
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest

/** Copies audio (or a video's sound) from the phone into the library. Call off the main thread. */
object Importer {
    enum class Result { ADDED, ALREADY_THERE, FAILED }

    fun add(context: Context, uri: Uri): Result {
        val temp = File(Library.musicDir, "import.part")
        return try {
            val name = nameOf(context, uri)
            val digest = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(uri)!!.use { input ->
                temp.outputStream().use { DigestInputStream(input, digest).copyTo(it) }
            }
            // Named "site-id" like a download, so the same file isn't added twice.
            val id = digest.digest().take(8).joinToString("") { "%02x".format(it) }
            if (Library.tracks.any { Library.sourceOf(it) == "local $id" }) return Result.ALREADY_THERE
            val copy = File(Library.musicDir, "local-$id.${extensionOf(context, uri, name)}")
            check(temp.renameTo(copy)) { "couldn't save" }
            keep(AudioOnly.from(copy), name.substringBeforeLast('.'))
        } catch (e: Exception) {
            Log.e("Importer", "couldn't import $uri", e)
            Result.FAILED
        } finally {
            temp.delete()
        }
    }

    /** Adds the copied file, with the details written inside it. Deletes it if it can't be played. */
    private fun keep(file: File, name: String): Result {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(file.path)
            fun text(key: Int) = reader.extractMetadata(key).orEmpty().trim()
            val duration = Trimmer.lengthOf(file)
            check(duration > 0) { "not audio" }
            val track = Track(
                file = file.name,
                title = text(MediaMetadataRetriever.METADATA_KEY_TITLE).ifEmpty { name },
                artist = text(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                durationMs = duration,
            )
            reader.embeddedPicture?.let { Covers.save(track, it) }
            Library.add(track)
            return Result.ADDED
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally {
            reader.release()
        }
    }

    private fun nameOf(context: Context, uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "Imported song"

    private fun extensionOf(context: Context, uri: Uri, name: String): String =
        name.substringAfterLast('.', "").lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,5}")) }
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(context.contentResolver.getType(uri))
            ?: "audio"
}
