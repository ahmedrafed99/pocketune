package app.pocketune.remote

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.util.Base64
import android.view.View
import android.view.WindowManager
import android.view.inspector.WindowInspector
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference

private const val WIDTH = 540f

/** The app's screen while it is showing, for the PC to look at. Nothing outside the app can be seen. */
object Screen {
    private var activity = WeakReference<Activity>(null)

    fun shown(screen: Activity) {
        activity = WeakReference(screen)
    }

    fun hidden() = activity.clear()

    /** Draws the app's windows, open dialogs and menus included. Main thread only. */
    fun picture(): Picture {
        val main = requireNotNull(activity.get()?.window?.decorView) {
            "Pocketune isn't on the screen. Ask the user to open it."
        }
        val scale = (WIDTH / main.width).coerceAtMost(1f)
        val bitmap = Bitmap.createBitmap((main.width * scale).toInt(), (main.height * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        // Before Android 10 only the main window can be found, so dialogs are missing there.
        val windows: List<View> = if (Build.VERSION.SDK_INT >= 29) WindowInspector.getGlobalWindowViews() else listOf(main)
        val origin = IntArray(2).also { main.getLocationOnScreen(it) }
        windows.filter { it.isShown }.forEach { window ->
            val at = IntArray(2).also { window.getLocationOnScreen(it) }
            val dim = (window.layoutParams as? WindowManager.LayoutParams)
                ?.takeIf { it.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0 }?.dimAmount ?: 0f
            if (window !== main && dim > 0) canvas.drawARGB((dim * 255).toInt(), 0, 0, 0)
            canvas.save()
            canvas.translate((at[0] - origin[0]).toFloat(), (at[1] - origin[1]).toFloat())
            window.draw(canvas)
            canvas.restore()
        }
        val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
        return Picture(Base64.encodeToString(bytes, Base64.NO_WRAP), "image/jpeg")
    }
}

fun screenTools() = listOf(
    Tool("screenshot", "See Pocketune's screen as the user sees it right now. Only works while the app is open.") {
        onMain { Screen.picture() }
    },
)
