package app.pocketune.ui

import android.app.Activity
import android.content.ClipboardManager
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.Toast
import app.pocketune.R
import app.pocketune.download.Clip
import app.pocketune.download.Link

/**
 * Paste a link, or import files from the phone. A video's preview opens as soon as its link is pasted;
 * a playlist waits for its Download button. [add] returns false if it couldn't use the text.
 */
fun showAddSheet(activity: Activity, add: (String, Clip?) -> Boolean, importFiles: () -> Unit) {
    val sheet = Sheet(
        activity, "Add a song",
        "Paste a video or playlist link. You can also share it to Pocketune from another app.",
    )
    val content = sheet.add(R.layout.sheet_add)
    val link = content.findViewById<EditText>(R.id.link)
    val playlist = content.findViewById<View>(R.id.download_playlist)
    var opened = false

    fun preview(url: String) {
        if (opened || Link.isPlaylist(url)) return
        opened = true
        sheet.dismiss()
        showPreviewSheet(activity, url) { chosen -> add(url, chosen) }
    }

    link.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(text: CharSequence, start: Int, count: Int, after: Int) = Unit

        override fun afterTextChanged(text: Editable) = Unit

        override fun onTextChanged(text: CharSequence, start: Int, before: Int, count: Int) {
            val url = findLink(text.toString())
            playlist.visibility = shownIf(url != null && Link.isPlaylist(url))
            // Many characters at once is a paste; a link typed by hand waits for the keyboard's Go.
            if (url != null && count - before > 1) preview(url)
        }
    })
    link.setOnEditorActionListener { _, _, _ ->
        linkIn(activity, link.text.toString(), part = false)?.let(::preview)
        true
    }
    content.findViewById<View>(R.id.paste).setOnClickListener {
        val copied = activity.getSystemService(ClipboardManager::class.java)
            .primaryClip?.getItemAt(0)?.coerceToText(activity)?.toString().orEmpty()
        if (findLink(copied) == null) {
            Toast.makeText(activity, "Copy a link first", Toast.LENGTH_SHORT).show()
        } else {
            link.text.clear()
            link.append(copied)
        }
    }
    playlist.setOnClickListener { if (add(link.text.toString(), null)) sheet.dismiss() }
    content.findViewById<View>(R.id.import_file).setOnClickListener {
        sheet.dismiss()
        importFiles()
    }
    sheet.show()
}
