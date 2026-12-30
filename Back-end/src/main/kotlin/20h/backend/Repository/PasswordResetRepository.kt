package Repository

import Database.DatabaseConnection
import java.time.LocalDateTime

// The only place that runs SQL on the `password_resets` table. All times are UTC.
object PasswordResetRepository {

    // One code per account: a new code replaces the old one
    fun save(accountId: Long, codeHash: String, expiresAt: LocalDateTime) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("REPLACE INTO password_resets (account_id, code_hash, expires_at) VALUES (?, ?, ?)").use { stmt ->
                stmt.setLong(1, accountId)
                stmt.setString(2, codeHash)
                stmt.setObject(3, expiresAt)
                stmt.executeUpdate()
            }
        }
    }

    // The hash of the code, or null if there is no code or it is expired
    fun findCodeHash(accountId: Long, now: LocalDateTime): String? = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT code_hash FROM password_resets WHERE account_id = ? AND expires_at > ?").use { stmt ->
            stmt.setLong(1, accountId)
            stmt.setObject(2, now)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.getString("code_hash") else null }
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
}
