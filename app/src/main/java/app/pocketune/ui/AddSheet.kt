package app.pocketune.ui

import android.app.Activity
import android.content.ClipboardManager
import android.view.View
import android.widget.EditText
import android.widget.Toast
import app.pocketune.R
import app.pocketune.download.Clip

/**
 * Paste a link to download, whole or in part, or import files from the phone.
 * [add] returns false if it couldn't use the text.
 */
fun showAddSheet(activity: Activity, add: (String, Clip?) -> Boolean, importFiles: () -> Unit) {
    val sheet = Sheet(
        activity, "Add a song",
        "Paste a video or playlist link. You can also share it to Pocketune from another app.",
    )
    val content = sheet.add(R.layout.sheet_add)
    val link = content.findViewById<EditText>(R.id.link)
    fun typed(id: Int) = content.findViewById<EditText>(id).text.toString()
    fun clipboard() = activity.getSystemService(ClipboardManager::class.java)
        .primaryClip?.getItemAt(0)?.coerceToText(activity)?.toString().orEmpty()

    /** What was typed, or whatever is on the clipboard if the box is empty. */
    fun pasted() = link.text.toString().ifBlank { clipboard() }

    /** Runs [action] with the typed times (null for the whole thing), unless they make no sense. */
    fun withTimes(action: (Clip?) -> Unit) {
        val from = typed(R.id.from)
        val to = typed(R.id.to)
        val whole = from.isBlank() && to.isBlank()
        val clip = if (whole) null else Clip.of(from, to) ?: run {
            Toast.makeText(activity, "Check the times: such as 12:30, with the end after the start", Toast.LENGTH_LONG).show()
            return
        }
        action(clip)
    }
    fun submit() = withTimes { if (add(pasted(), it)) sheet.dismiss() }
    content.findViewById<View>(R.id.paste).setOnClickListener { link.setText(clipboard()) }
    content.findViewById<View>(R.id.download).setOnClickListener { submit() }
    content.findViewById<View>(R.id.preview).setOnClickListener {
        withTimes { typedTimes ->
            val url = linkIn(activity, pasted(), part = true) ?: return@withTimes
            sheet.dismiss()
            showPreviewSheet(activity, url, typedTimes) { chosen -> add(url, chosen) }
        }
    }
    content.findViewById<View>(R.id.import_file).setOnClickListener {
        sheet.dismiss()
        importFiles()
    }
    link.setOnEditorActionListener { _, _, _ -> submit(); true }
    sheet.show()
}
