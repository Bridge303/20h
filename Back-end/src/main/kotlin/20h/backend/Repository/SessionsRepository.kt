package Repository

import Database.DatabaseConnection
import java.sql.ResultSet
import java.time.LocalDateTime
import kotlin.use

object SessionsRepository {

    private const val COLUMNS =
        "session_id, account_id, token_hash, expires_at"

    fun findSession(tokenHash: String, current_time: LocalDateTime): SessionsRow? = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM sessions WHERE token_hash = ? AND expires_at > ?").use { stmt ->
            stmt.setString(1, tokenHash)
            stmt.setObject(2, current_time)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.toSessionsRow() else null }
        }
    }

    fun endSession(tokenHash: String) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("DELETE FROM sessions WHERE token_hash = ?").use { stmt ->
                stmt.setString(1, tokenHash)
                stmt.executeUpdate()
            }
        }
    }

    fun endAllSessions(accountId: Long) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("DELETE FROM sessions WHERE account_id = ?").use { stmt ->
                stmt.setLong(1, accountId)
                stmt.executeUpdate()
            }
        }
    }

    fun create(accountId: Long, tokenHash: String, expiresAt: LocalDateTime) {
        val sql = "INSERT INTO sessions (account_id, token_hash, expires_at) VALUES (?, ?, ?)"

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, accountId)
                stmt.setString(2, tokenHash)
                stmt.setObject(3, expiresAt)
                stmt.executeUpdate()
            }
        }
    }

    // Turns the CURRENT row of a result into an sessionRow. Shared by every SELECT above.
    private fun ResultSet.toSessionsRow() = SessionsRow(
        sessionId = getLong("session_id"),
        accountId = getLong("account_id"),
        tokenHash = getString("token_hash"),
        expiresAt = getObject("expires_at", LocalDateTime::class.java),
    )
}