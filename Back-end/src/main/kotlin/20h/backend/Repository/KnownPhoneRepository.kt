package Repository

import Database.DatabaseConnection

// The only place that runs SQL on the `known_phones` table
object KnownPhoneRepository {

    fun save(accountId: Long, tokenHash: String) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("INSERT INTO known_phones (token_hash, account_id) VALUES (?, ?)").use { stmt ->
                stmt.setString(1, tokenHash)
                stmt.setLong(2, accountId)
                stmt.executeUpdate()
            }
        }
    }

    fun exists(accountId: Long, tokenHash: String): Boolean = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT 1 FROM known_phones WHERE token_hash = ? AND account_id = ?").use { stmt ->
            stmt.setString(1, tokenHash)
            stmt.setLong(2, accountId)
            stmt.executeQuery().use { rs -> rs.next() }
        }
    }

    fun delete(accountId: Long, tokenHash: String) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("DELETE FROM known_phones WHERE account_id = ? AND token_hash = ?").use { stmt ->
                stmt.setLong(1, accountId)
                stmt.setString(2, tokenHash)
                stmt.executeUpdate()
            }
        }
    }

    // Deletes every known phone of this account, except the one with this hash
    fun deleteAll(accountId: Long, exceptHash: String) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("DELETE FROM known_phones WHERE account_id = ? AND token_hash <> ?").use { stmt ->
                stmt.setLong(1, accountId)
                stmt.setString(2, exceptHash)
                stmt.executeUpdate()
            }
        }
    }
}
