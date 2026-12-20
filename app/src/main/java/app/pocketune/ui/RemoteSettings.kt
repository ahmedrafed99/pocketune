package app.pocketune.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.view.View
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import app.pocketune.R
import app.pocketune.remote.Confirmation
import app.pocketune.remote.Confirmations
import app.pocketune.remote.RemoteAccess

/** The PC control lines of the settings sheet. */
fun addRemoteSettings(activity: Activity, sheet: Sheet, maintenance: Maintenance) {
    val control = sheet.setting(R.drawable.ic_wifi, "PC control", "")
    val toggle = control.findViewById<Switch>(R.id.setting_switch).apply { visibility = View.VISIBLE }
    val copy = sheet.setting(R.drawable.ic_plus, "Copy setup info", "Paste it into Claude Code on your PC", "Copy") {
        val text = RemoteAccess.setupText()
        if (text == null) toast(activity, "Connect to Wi-Fi first")
        else {
            activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Pocketune", text))
            toast(activity, "Copied. It contains your secret token.")
        }
    }
    val reset = sheet.setting(R.drawable.ic_update, "Reset token", "Disconnects the PC until you set it up again", "›") {
        confirm(activity, "Reset token", "The PC will need the new setup info.", "Reset") {
            RemoteAccess.newToken()
            toast(activity, "Token reset")
        }
    }

    val show: () -> Unit = {
        val on = RemoteAccess.enabled
        toggle.isChecked = on
        control.findViewById<TextView>(R.id.setting_note).text =
            if (on) RemoteAccess.url ?: "Connect to Wi-Fi to use it" else "Let Claude on your PC manage your music"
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
