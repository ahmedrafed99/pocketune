package app.pocketune.ui

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import app.pocketune.library.Importer
import app.pocketune.util.mainThread
import kotlin.concurrent.thread

/** Lets the user pick files on the phone and adds them as songs. [onStart] runs once some were picked. */
class FileImport(private val activity: Activity, private val onStart: () -> Unit) {
    fun pick() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "video/*", "application/ogg"))
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        activity.startActivityForResult(intent, REQUEST)
    }

    /** The picker's answer, passed on by the activity. */
    fun picked(request: Int, result: Int, data: Intent?) {
        if (request != REQUEST || result != Activity.RESULT_OK || data == null) return
        val many = data.clipData
        val files = if (many != null) (0 until many.itemCount).map { many.getItemAt(it).uri }
        else listOfNotNull(data.data)
        if (files.isEmpty()) return
        onStart()
        val context = activity.applicationContext
        toast("Importing…")
        thread {
            val results = files.map { Importer.add(context, it) }
            mainThread.post { toast(summary(results)) }
        }
    }

    private fun summary(results: List<Importer.Result>): String {
        fun count(result: Importer.Result) = results.count { it == result }
        val already = count(Importer.Result.ALREADY_THERE)
        val failed = count(Importer.Result.FAILED)
        return listOfNotNull(
            "Added ${songCount(count(Importer.Result.ADDED))}",
            "$already already there".takeIf { already > 0 },
            "$failed couldn't be read".takeIf { failed > 0 },
        ).joinToString(" · ")
    }

    private fun toast(text: String) = Toast.makeText(activity.applicationContext, text, Toast.LENGTH_LONG).show()

    private companion object {
        const val REQUEST = 1
    }
}
