package Security

import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

// Allows 5 login tries per email every 15 minutes
object LoginLimiter {
    private const val MAX_TRIES = 5
    private val WINDOW: Duration = Duration.ofMinutes(15)

    private class Tries(val count: Int, val started: Instant)
    private val tries = ConcurrentHashMap<String, Tries>()

    // Counts this try. Returns false when there were too many.
    fun allowTry(email: String, now: Instant = Instant.now()): Boolean {
        tries.values.removeIf { it.started.plus(WINDOW).isBefore(now) }      // forget old ones
        val current = tries.merge(email, Tries(1, now)) { old, _ -> Tries(old.count + 1, old.started) }
        return current!!.count <= MAX_TRIES // True or False Depending if current count is greater/smaller then Max Tries (5)
    }

    // Call this after a correct login
    fun reset(email: String) { tries.remove(email) }
}