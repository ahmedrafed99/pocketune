package app.pocketune.ui

import android.app.Activity
import android.app.AlertDialog
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.Switch
import android.widget.TextView
import app.pocketune.BuildConfig
import app.pocketune.R
import app.pocketune.download.DownloadService
import app.pocketune.library.Covers
import app.pocketune.library.Library
import app.pocketune.library.SyncedLink
import app.pocketune.library.SyncedLinks
import app.pocketune.remote.RemoteAccess
import app.pocketune.util.Prefs
import java.util.Locale

/** The ⋯ menu. */
fun showSettingsSheet(activity: Activity, maintenance: Maintenance) {
    val sheet = Sheet(activity, "Settings")

    sheet.section("Downloads")
    val synced = SyncedLinks.all.size
    sheet.setting(
        R.drawable.ic_playlist, "Synced links", "$synced ${if (synced == 1) "playlist" else "playlists"}", "›",
    ) {
        sheet.dismiss()
        showSyncedLinks(activity)
    }
    val wifi = sheet.setting(R.drawable.ic_wifi, "Wi-Fi only", "")
    val toggle = wifi.switch()
    toggle.isChecked = Prefs.wifiOnly
    wifi.setOnClickListener {
        Prefs.wifiOnly = !Prefs.wifiOnly
        toggle.isChecked = Prefs.wifiOnly
        DownloadService.resume(activity)
    }

    sheet.section("Connect")
    sheet.setting(R.drawable.ic_wifi, "PC control", if (RemoteAccess.enabled) "On" else "Off", "›") {
        sheet.dismiss()
        showRemoteSheet(activity, maintenance)
    }

    sheet.section("App")
    sheet.setting(R.drawable.ic_update, "Check for updates", "", "›") {
        sheet.dismiss()
        maintenance.checkForUpdates()
    }
    if (!maintenance.backgroundAllowed) {
        sheet.setting(R.drawable.ic_battery, "Background playback", "Keeps music going with the screen off", "Allow") {
            sheet.dismiss()
            maintenance.allowBackground(askedByUser = true)
        }
    }

    val bytes = Library.tracks.sumOf { Library.fileOf(it).length() } + Covers.totalBytes()
    val size = String.format(Locale.US, "%.0f MB", bytes / 1_000_000.0)
    sheet.body.addView(TextView(sheet.context).apply {
        text = "${songCount(Library.tracks.size)} · $size · Version ${BuildConfig.VERSION_NAME}"
        textSize = 12f
        setTextColor(activity.getColor(R.color.mute))
        gravity = Gravity.CENTER
        setPadding(0, context.dp(14), 0, 0)
    })
    sheet.show()
}

/** One line of a settings sheet. */
fun Sheet.setting(icon: Int, title: String, note: String, value: String = "", action: ((View) -> Unit)? = null): View =
    add(R.layout.setting).apply {
        findViewById<ImageView>(R.id.setting_icon).setImageResource(icon)
        findViewById<TextView>(R.id.setting_title).text = title
        note(note)
        findViewById<TextView>(R.id.setting_value).text = value
        if (action != null) setOnClickListener(action)
    }

/** The small print under a setting's title; hidden when there is none. */
fun View.note(text: String) = findViewById<TextView>(R.id.setting_note).run {
    this.text = text
    visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
}

/** Shows the line's on/off switch. */
fun View.switch(): Switch = findViewById<Switch>(R.id.setting_switch).also { it.visibility = View.VISIBLE }

private fun showSyncedLinks(activity: Activity) {
    val saved = SyncedLinks.all
    val dialog = AlertDialog.Builder(activity).setTitle("Synced links").setNegativeButton("Close", null)
    if (saved.isEmpty()) dialog.setMessage("Paste a playlist link and it will appear here.")
    else dialog.setItems(saved.map { it.name }.toTypedArray()) { _, index -> stopSyncing(activity, saved[index]) }
    dialog.show()
}

private fun stopSyncing(activity: Activity, link: SyncedLink) {
    AlertDialog.Builder(activity)
        .setTitle(link.name)
        .setMessage("Stop syncing this playlist? Its songs stay on your phone.")
        .setPositiveButton("Stop syncing") { _, _ -> SyncedLinks.forget(link.url) }
        .setNegativeButton("Cancel", null)
        .show()
}
