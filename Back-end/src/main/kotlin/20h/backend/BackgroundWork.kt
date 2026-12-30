package Functions

import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

// For slow work that the app shouldn't wait for, like sending an email.
// Every kind of work has its own queue, so a flood in one can't get in the way of another.
object BackgroundWork {

    // Quick work that a stranger can start, like looking up an email. That's why there is a maximum.
    val searches = WorkQueue("searches", threads = 2, maxWaiting = 10_000)

    // Emails to accounts that really exist
    val emails = WorkQueue("emails", threads = 2, maxWaiting = 1_000)

    // Never skipped. ONLY use this for work that a stranger can't start.
    val importantEmails = WorkQueue("important-emails", threads = 1, maxWaiting = Int.MAX_VALUE)
}

class WorkQueue(private val queueName: String, threads: Int, maxWaiting: Int) {

    // The tests replace this, so they don't have to wait
    @Volatile
    internal var executor: Executor = ThreadPoolExecutor(
        threads, threads, 0, TimeUnit.SECONDS, LinkedBlockingQueue(maxWaiting),
        { job -> Thread(job, queueName).apply { isDaemon = true } },
        { _, _ -> println("The queue '$queueName' is full, skipped one job") }
    )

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
