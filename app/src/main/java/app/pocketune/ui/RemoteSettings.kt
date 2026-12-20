package app.pocketune.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.view.Gravity
import android.view.View
import android.widget.TextView
import android.widget.Toast
import app.pocketune.R
import app.pocketune.remote.Confirmation
import app.pocketune.remote.Confirmations
import app.pocketune.remote.RemoteAccess

/** The PC control page, reached from the settings sheet. */
fun showRemoteSheet(activity: Activity, maintenance: Maintenance) {
    val sheet = Sheet(activity, "PC control")
    sheet.onBack { showSettingsSheet(activity, maintenance) }

    val control = sheet.setting(R.drawable.ic_wifi, "Let Claude manage my music", "")
    val toggle = control.switch()
    val copy = TextView(sheet.context).apply {
        text = "Copy setup info"
        textSize = 14f
        gravity = Gravity.CENTER
        setBackgroundResource(R.drawable.pill_solid)
        setTextColor(activity.getColor(R.color.on_accent))
    }
    sheet.body.addView(copy, sheet.rowParams(activity.dp(46)))
    val reset = TextView(sheet.context).apply {
        text = "Reset token"
        textSize = 13f
        gravity = Gravity.CENTER
        setTextColor(activity.getColor(R.color.mute))
    }
    sheet.body.addView(reset, sheet.rowParams(activity.dp(44)))

    copy.setOnClickListener {
        val text = RemoteAccess.setupText()
        if (text == null) toast(activity, "Connect to Wi-Fi first")
        else {
            activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Pocketune", text))
            toast(activity, "Copied. It contains your secret token.")
        }
    }
    reset.setOnClickListener {
        confirm(activity, "Reset token", "The PC will need the new setup info.", "Reset") {
            RemoteAccess.newToken()
            toast(activity, "Token reset")
        }
    }

    val show: () -> Unit = {
        val on = RemoteAccess.enabled
        toggle.isChecked = on
        control.note(if (on) RemoteAccess.url ?: "Connect to Wi-Fi to use it" else "From a PC on the same Wi-Fi")
        copy.visibility = if (on) View.VISIBLE else View.GONE
        reset.visibility = copy.visibility
    }
    control.setOnClickListener {
        RemoteAccess.set(activity, !RemoteAccess.enabled)
        // Lets it keep answering, and start downloads, with the screen off.
        if (RemoteAccess.enabled) maintenance.allowBackground(askedByUser = false)
    }
    show()
    RemoteAccess.changed.add(show)
    sheet.onDismiss { RemoteAccess.changed.remove(show) }
    sheet.show()
}

/** Shows the oldest request from the PC that still needs an answer. */
class ConfirmationPrompt(private val activity: Activity) {
    private var showing: AlertDialog? = null

    fun show() {
        if (activity.isFinishing || showing?.isShowing == true) return
        val request: Confirmation = Confirmations.next ?: return
        // Dismissing it without choosing leaves the request waiting.
        showing = confirm(
            activity, request.title, request.message, "Delete",
            declined = { request.answer(false) },
        ) { request.answer(true) }
    }
}

private fun toast(activity: Activity, text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
