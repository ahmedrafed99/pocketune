package app.pocketune.ui

import android.app.Activity
import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.SeekBar

/** Small pieces shared by the screens. */
fun SeekBar.onChange(change: (value: Int) -> Unit) = setOnSeekBarChangeListener(
    object : SeekBar.OnSeekBarChangeListener {
        override fun onStartTrackingTouch(bar: SeekBar) = Unit
        override fun onStopTrackingTouch(bar: SeekBar) = Unit
        override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
            if (fromUser) change(value)
        }
    }
)

fun afterTyping(change: (String) -> Unit) = object : TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
    override fun afterTextChanged(s: Editable) = change(s.toString())
}

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

fun Activity.hideKeyboard(from: View) {
    getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(from.windowToken, 0)
    from.clearFocus()
}
