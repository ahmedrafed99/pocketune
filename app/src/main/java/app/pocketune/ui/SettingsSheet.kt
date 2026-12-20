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
import app.pocketune.util.Prefs
import java.util.Locale

/** The ⋯ menu. */
fun showSettingsSheet(activity: Activity, maintenance: Maintenance) {
    val sheet = Sheet(activity, "Settings")

    sheet.setting(R.drawable.ic_playlist, "Synced links", "Online playlists that stay up to date", "›") {
        sheet.dismiss()
        showSyncedLinks(activity)
    }
    sheet.setting(R.drawable.ic_update, "Check for updates", "App and downloader", "›") {
        sheet.dismiss()
        maintenance.checkForUpdates()
    }
    sheet.setting(
        R.drawable.ic_battery, "Background playback", "Keeps music going with the screen off",
        if (maintenance.backgroundAllowed) "Allowed" else "Allow",
    ) {
        sheet.dismiss()
        maintenance.allowBackground(askedByUser = true)
    }
    val wifi = sheet.setting(R.drawable.ic_wifi, "Download on Wi-Fi only", "Saves your mobile data")
    val toggle = wifi.findViewById<Switch>(R.id.setting_switch)
    toggle.visibility = View.VISIBLE
    toggle.isChecked = Prefs.wifiOnly
    wifi.setOnClickListener {
        Prefs.wifiOnly = !Prefs.wifiOnly
        toggle.isChecked = Prefs.wifiOnly
        DownloadService.resume(activity)
    }
    addRemoteSettings(activity, sheet, maintenance)
    val bytes = Library.tracks.sumOf { Library.fileOf(it).length() } + Covers.totalBytes()
    sheet.setting(
        R.drawable.ic_storage, "Storage used", songCount(Library.tracks.size),
        String.format(Locale.US, "%.0f MB", bytes / 1_000_000.0),
    )
    sheet.body.addView(TextView(sheet.context).apply {
        text = "Pocketune · Version ${BuildConfig.VERSION_NAME}"
        textSize = 12f
        setTextColor(activity.getColor(R.color.mute))
        gravity = Gravity.CENTER
        setPadding(0, context.dp(14), 0, 0)
    })
    sheet.show()
}

/** One line of the settings sheet. */
fun Sheet.setting(icon: Int, title: String, note: String, value: String = "", action: ((View) -> Unit)? = null): View =
    add(R.layout.setting).apply {
        findViewById<ImageView>(R.id.setting_icon).setImageResource(icon)
        findViewById<TextView>(R.id.setting_title).text = title
        findViewById<TextView>(R.id.setting_note).text = note
        findViewById<TextView>(R.id.setting_value).text = value
        if (action != null) setOnClickListener(action)
    }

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
