package Repository

import Database.DatabaseConnection
import java.sql.ResultSet
import java.time.LocalDateTime
import kotlin.use

// The only place that runs SQL on the `accounts` table.
object InviteCodeRepository {

    private const val COLUMNS =
        "account_id, code_hash, owner_role, expires_at"

    fun findInviteCode(codeHash: String, currentTime: LocalDateTime): InviteCodeRow? = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM invite_code WHERE code_hash = ? AND expires_at > ?").use { st ->
            st.setString(1, codeHash)
            st.setObject(2, currentTime)
            st.executeQuery().use { rs -> if (rs.next()) rs.toInviteCodeRow() else null }
        }
    }

    fun use(codeHash: String): Boolean {
        val sql = "DELETE FROM invite_code WHERE code_hash = ?"

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, codeHash)
                stmt.executeUpdate() == 1
            }
        }
    }

    fun removeExpiredCodes(accountId: Long, currentTime: LocalDateTime) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("DELETE FROM invite_code WHERE account_id = ? AND expires_at <= ?").use { stmt ->
                stmt.setLong(1, accountId)
                stmt.setObject(2, currentTime)
                stmt.executeUpdate()
            }
        }
    }

    fun removeAllCodes(accountId: Long) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("DELETE FROM invite_code WHERE account_id = ?").use { stmt ->
                stmt.setLong(1, accountId)
                stmt.executeUpdate()
            }
        }
    }

    fun shortenCodes(accountId: Long, updatedExpiry: LocalDateTime) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("UPDATE invite_code SET expires_at = ? WHERE account_id = ? AND expires_at >= ?").use { stmt ->
                stmt.setObject(1, updatedExpiry)
                stmt.setLong(2, accountId)
                stmt.setObject(3, updatedExpiry)
                stmt.executeUpdate()
            }
        }
    }

    fun save(accountId: Long, codeHash: String, ownerRole: OwnerRole, expiresAt: LocalDateTime) {
        val sql = "INSERT INTO invite_code (account_id, code_hash, owner_role, expires_at) VALUES (?, ?, ?, ?)"

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, accountId)
                stmt.setString(2, codeHash)
                stmt.setString(3, ownerRole.name)
                stmt.setObject(4, expiresAt)
                stmt.executeUpdate()
            }
        }
    }

    // Turns the CURRENT row of a result into an AccountRow. Shared by every SELECT above.
    private fun ResultSet.toInviteCodeRow() = InviteCodeRow(
        accountId = getLong("account_id"),
        codeHash = getString("code_hash"),
        ownerRole = OwnerRole.valueOf(getString("owner_role")),
        expiresAt = getObject("expires_at", LocalDateTime::class.java),
    )
}