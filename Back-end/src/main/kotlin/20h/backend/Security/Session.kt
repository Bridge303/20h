package Security

import Repository.SessionsRepository
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Base64
import java.util.Objects.hash
import java.util.concurrent.ConcurrentHashMap

// FIX 2: "Who is doing this action?" must come from the login token, never from the request.
//
// Flow for every API request later:
//   1. The app sends its token (for example in the Authorization header).
//   2. The server calls SessionStore.findSession(token).
//   3. If that returns null -> reply 401 Unauthorized.
//   4. Otherwise pass the Session to the backend functions. They take the acting user's ID
//      ONLY from session.user_ID, so a client can't pretend to be someone else.
//
// A Session can only be created by SessionStore after a successful login (internal constructor).
class Session internal constructor(
    val user_ID: Int,
    val expires_at: Instant
) {
    fun isExpired(now: Instant = Instant.now()): Boolean = now.isAfter(expires_at)
}

// In-memory store for now. When the database is connected, move this to a `sessions` table
// and store only a hash of the token there (same idea as passwords).
object SessionStore {       // USING OBJECT BECAUSE IT ONLY HAS 1 MAX ITEM
    private val SESSION_LIFETIME: Duration = Duration.ofDays(30)
    private const val TOKEN_BYTES = 32

    private val random = SecureRandom()
    private val sessions = ConcurrentHashMap<String, Session>()

    // Call this ONLY after PasswordHasher.verify(...) returned true at login.
    fun createSession(user_ID: Int): String {
        val bytes = ByteArray(TOKEN_BYTES).also { random.nextBytes(it) }
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        val hash = hashToken(token)
        val expiry = LocalDateTime.now(ZoneOffset.UTC).plus(SESSION_LIFETIME)

        SessionsRepository.create(user_ID.toLong(), hash, expiry)
        return token
    }

    // Returns null for an unknown or expired token -> the API must answer 401.
    fun findSession(token: String): Session? {
        val now = LocalDateTime.now(ZoneOffset.UTC)
        val hash = hashToken(token)
        val row = SessionsRepository.findSession(hash, now) ?: return null

        return Session(row.accountId.toInt(), row.expiresAt.toInstant(ZoneOffset.UTC))
    }

    // Logout, or "log out everywhere" after a password change.
    fun endSession(token: String) {
        val hash = hashToken(token)
        SessionsRepository.endSession(hash) }
    fun endAllSessionsForUser(user_ID: Int) {
        SessionsRepository.endAllSessions(user_ID.toLong())
    }
}
