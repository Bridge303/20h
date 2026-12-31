package Repository

import java.time.LocalDateTime

data class SessionsRow(
    val sessionId: Long,
    val accountId: Long,
    val tokenHash: String,
    val expiresAt: LocalDateTime,
)