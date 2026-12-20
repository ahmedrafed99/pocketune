package app.pocketune.ui

import android.app.Activity
import android.app.Dialog
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import app.pocketune.R

/** A panel that slides up from the bottom. Fill [body], then [show]. */
class Sheet(activity: Activity, title: String, subtitle: String = "") {
    private val dialog = Dialog(activity, R.style.SheetDialog)
    private val root: View = LayoutInflater.from(dialog.context).inflate(R.layout.sheet, null)
    val context get() = dialog.context
    val body: LinearLayout = root.findViewById(R.id.sheet_body)

    init {
        root.findViewById<TextView>(R.id.sheet_title).text = title
        root.findViewById<TextView>(R.id.sheet_subtitle).apply {
            text = subtitle
            visibility = if (subtitle.isEmpty()) View.GONE else View.VISIBLE
        }
        dialog.setContentView(root)
    }

    /** Adds a layout to the sheet and returns it. */
    fun add(layout: Int): View =
        LayoutInflater.from(context).inflate(layout, body, false).also { body.addView(it) }

    fun onDismiss(action: () -> Unit) = dialog.setOnDismissListener { action() }

    fun show() {
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            decorView.setPadding(0, 0, 0, 0)
            setGravity(Gravity.BOTTOM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            setWindowAnimations(android.R.style.Animation_InputMethod)
        }
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    fun dismiss() = dialog.dismiss()
}
