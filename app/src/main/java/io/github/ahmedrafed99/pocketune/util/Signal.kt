package io.github.ahmedrafed99.pocketune.util

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArraySet

val mainThread = Handler(Looper.getMainLooper())

/** "Something changed" notification; listeners always run on the main thread. */
class Signal {
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    fun add(listener: () -> Unit) { listeners.add(listener) }
    fun remove(listener: () -> Unit) { listeners.remove(listener) }
    fun emit() { mainThread.post { listeners.forEach { it() } } }
}
