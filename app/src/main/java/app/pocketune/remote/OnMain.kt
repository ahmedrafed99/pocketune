package app.pocketune.remote

import app.pocketune.util.mainThread
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/** Runs [work] on the main thread, where the library and player are used, and waits for it. */
fun <T> onMain(work: () -> T): T {
    val task = FutureTask(work)
    mainThread.post(task)
    try {
        return task.get(10, TimeUnit.SECONDS)
    } catch (e: java.util.concurrent.ExecutionException) {
        throw e.cause ?: e
    }
}
