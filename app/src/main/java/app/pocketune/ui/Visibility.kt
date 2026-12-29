package app.pocketune.ui

import android.view.View

/** A view's visibility, from whether it should be seen. */
fun shownIf(shown: Boolean) = if (shown) View.VISIBLE else View.GONE
