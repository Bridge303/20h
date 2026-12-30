package Functions

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executor
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

// For slow work that the app shouldn't wait for, like sending an email.
object BackgroundWork {

    // 2 jobs at the same time and at most 200 waiting, so a flood of requests can't fill up the memory
    private val pool = ThreadPoolExecutor(
        2, 2, 0, TimeUnit.SECONDS, ArrayBlockingQueue(200),
        { job -> Thread(job, "background-work").apply { isDaemon = true } },
        { _, _ -> println("Background work is full, skipped one job") }
    )

    // The tests replace this, so they don't have to wait
    @Volatile
    internal var executor: Executor = pool

    fun start(name: String, work: () -> Unit) {
        executor.execute {
            try {
                work()
            } catch (e: Exception) {
                println("Background work failed: $name (${e.javaClass.simpleName})")    // no emails or codes in the logs
            }
        }
    }
}
