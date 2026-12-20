package app.pocketune.ui

import android.app.Activity
import android.content.ClipboardManager
import android.view.View
import android.widget.EditText
import app.pocketune.R

/** Paste a link to download. [add] returns false if there was no link in the text. */
fun showAddSheet(activity: Activity, add: (String) -> Boolean) {
    val sheet = Sheet(
        activity, "Add a song",
        "Paste a video or playlist link. You can also share it to Pocketune from another app.",
    )
    val content = sheet.add(R.layout.sheet_add)
    val link = content.findViewById<EditText>(R.id.link)
    fun clipboard() = activity.getSystemService(ClipboardManager::class.java)
        .primaryClip?.getItemAt(0)?.coerceToText(activity)?.toString().orEmpty()

    /** Uses what was typed, or whatever is on the clipboard if the box is empty. */
    fun submit() {
        if (add(link.text.toString().ifBlank { clipboard() })) sheet.dismiss()
    }
    content.findViewById<View>(R.id.paste).setOnClickListener { link.setText(clipboard()) }
    content.findViewById<View>(R.id.download).setOnClickListener { submit() }
    link.setOnEditorActionListener { _, _, _ -> submit(); true }
    sheet.show()
}
