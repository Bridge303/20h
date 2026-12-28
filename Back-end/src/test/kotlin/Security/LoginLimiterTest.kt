import Security.LoginLimiter
import java.time.Instant
import kotlin.test.*

class LoginLimiterTest {
    private val now = Instant.now()

    @Test
    fun `sixth try is refused until the time is over`() {
        repeat(5) { assertTrue(LoginLimiter.allowTry("limit@example.com", now)) }
        assertFalse(LoginLimiter.allowTry("limit@example.com", now))
        assertTrue(LoginLimiter.allowTry("limit@example.com", now.plusSeconds(16 * 60)))
    }

    @Test
    fun `correct login starts the count again`() {
        repeat(5) { LoginLimiter.allowTry("reset@example.com", now) }
        LoginLimiter.reset("reset@example.com")
        assertTrue(LoginLimiter.allowTry("reset@example.com", now))
    }
}