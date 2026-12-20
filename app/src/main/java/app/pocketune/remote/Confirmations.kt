package app.pocketune.remote

import android.content.Context
import app.pocketune.util.Notifications
import app.pocketune.util.Signal

/** Something the PC asked for that only happens once the user agrees on the phone. */
class Confirmation(val id: String, val title: String, val message: String, private val action: () -> Unit) {
    var state = "waiting for the user to confirm on the phone"
        private set
    var waiting = true
        private set

    fun answer(approved: Boolean) {
        if (!waiting) return
        waiting = false
        if (approved) action()
        state = if (approved) "approved and done" else "declined by the user"
        Confirmations.changed.emit()
    }
}

/** Requests waiting for an answer. Forgotten when the app is closed. Main thread only. */
object Confirmations {
    val changed = Signal()
    private val all = mutableListOf<Confirmation>()

    val next get() = all.firstOrNull { it.waiting }

    fun find(id: String) = all.firstOrNull { it.id == id }

    fun ask(context: Context, title: String, message: String, action: () -> Unit): Confirmation {
        val request = Confirmation((all.size + 1).toString(), title, message, action)
        all += request
        Notifications.show(
            context, Notifications.CONFIRM_ID,
            Notifications.builder(context, Notifications.REQUESTS)
                .setContentTitle("Your PC asks to confirm")
                .setContentText(title)
                .setAutoCancel(true)
                .build(),
        )
        changed.emit()
        return request
    }
}
