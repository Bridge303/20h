package Repository

import Database.DatabaseConnection
import java.time.LocalDateTime

// The only place that runs SQL on the `password_resets` table. All times are UTC.
// An account can have several codes at once, so a new request never breaks a code someone is typing.
object PasswordResetRepository {

    fun save(accountId: Long, codeHash: String, expiresAt: LocalDateTime) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("INSERT INTO password_resets (code_hash, account_id, expires_at) VALUES (?, ?, ?)").use { stmt ->
                stmt.setString(1, codeHash)
                stmt.setLong(2, accountId)
                stmt.setObject(3, expiresAt)
                stmt.executeUpdate()
            }
        }
    }

    // Which account this code belongs to, or null if the code is wrong or expired
    fun findAccountId(codeHash: String, now: LocalDateTime): Long? = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT account_id FROM password_resets WHERE code_hash = ? AND expires_at > ?").use { stmt ->
            stmt.setString(1, codeHash)
            stmt.setObject(2, now)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.getLong("account_id") else null }
        }
    }

    // Returns true for only ONE request, also when two arrive at the same moment. So a code works once.
    fun use(accountId: Long, codeHash: String): Boolean = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("DELETE FROM password_resets WHERE account_id = ? AND code_hash = ?").use { stmt ->
            stmt.setLong(1, accountId)
            stmt.setString(2, codeHash)
            stmt.executeUpdate() == 1
        }
    }

    // After a reset: the other codes may not work anymore
    fun deleteAll(accountId: Long) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("DELETE FROM password_resets WHERE account_id = ?").use { stmt ->
                stmt.setLong(1, accountId)
                stmt.executeUpdate()
            }
        }
    }

    fun deleteExpired(accountId: Long, now: LocalDateTime) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("DELETE FROM password_resets WHERE account_id = ? AND expires_at <= ?").use { stmt ->
                stmt.setLong(1, accountId)
                stmt.setObject(2, now)
                stmt.executeUpdate()
            }
        }
    }
}
