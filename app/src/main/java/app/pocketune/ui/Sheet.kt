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

    /** The small line under the title; hidden while empty. */
    var subtitle: String = subtitle
        set(value) {
            field = value
            root.findViewById<TextView>(R.id.sheet_subtitle).apply {
                text = value
                visibility = if (value.isEmpty()) View.GONE else View.VISIBLE
            }
        }

    init {
        root.findViewById<TextView>(R.id.sheet_title).text = title
        this.subtitle = subtitle
        dialog.setContentView(root)
    }

    /** Adds a layout to the sheet and returns it. */
    fun add(layout: Int): View =
        LayoutInflater.from(context).inflate(layout, body, false).also { body.addView(it) }

    /** Turns the title into a way back to where this sheet was opened from. */
    fun onBack(action: () -> Unit) = root.findViewById<TextView>(R.id.sheet_title).run {
        text = "‹  $text"
        setOnClickListener {
            dismiss()
            action()
        }
    }

    /** A small label over a group of lines. */
    fun section(title: String) = body.addView(TextView(context).apply {
        text = title.uppercase()
        textSize = 11.5f
        letterSpacing = 0.08f
        setTextColor(context.getColor(R.color.mute))
        setPadding(context.dp(22), context.dp(12), context.dp(22), context.dp(2))
    })

    /** A line that closes the sheet and does something. */
    fun action(title: String, note: String, icon: Int, run: () -> Unit) =
        context.inflateRow(body).apply {
            body.addView(this)
            bindRow(title, note, icon = icon)
            setOnClickListener {
                dismiss()
                run()
            }
        }

    /** For a full-width control of the given height. */
    fun rowParams(height: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height).apply {
        setMargins(context.dp(22), context.dp(10), context.dp(22), 0)
    }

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
