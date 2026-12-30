package Repository

import Database.DatabaseConnection
import java.sql.ResultSet
import java.sql.Statement
import kotlin.use

// The only place that runs SQL on the `accounts` table.
object AccountRepository {

    private const val COLUMNS =
        "id, name, email, phone, password_hash, emergency_contact_name, emergency_contact_phone"

    fun findByEmail(email: String): AccountRow? = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM accounts WHERE email = ?").use { st ->
            st.setString(1, email)
            st.executeQuery().use { rs -> if (rs.next()) rs.toAccountRow() else null }
        }
    }

    fun findById(id: Long): AccountRow? = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM accounts WHERE id = ?").use { st ->
            st.setLong(1, id)
            st.executeQuery().use { rs -> if (rs.next()) rs.toAccountRow() else null }
        }
    }

    fun updatePasswordHash(accountId: Long, newHash: String): Boolean {
        val sql = "UPDATE accounts SET password_hash = ? WHERE id = ?"

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, newHash)
                stmt.setLong(2, accountId)
                stmt.executeUpdate() == 1
            }
        }
    }

    fun create(name: String, email: String, phone: String, passwordHash: String): Long {
        val sql = "INSERT INTO accounts (name, email, phone, password_hash) VALUES (?, ?, ?, ?)"

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { stmt ->
                stmt.setString(1, name)
                stmt.setString(2, email)
                stmt.setString(3, phone)
                stmt.setString(4, passwordHash)
                stmt.executeUpdate()
                stmt.generatedKeys.use { keys ->
                    keys.next()
                    keys.getLong(1)
                }
            }
        }
    }

    // Turns the CURRENT row of a result into an AccountRow. Shared by every SELECT above.
    private fun ResultSet.toAccountRow() = AccountRow(
        id = getLong("id"),
        name = getString("name"),
        email = getString("email"),
        phone = getString("phone"),
        passwordHash = getString("password_hash"),
        emergencyContactName = getString("emergency_contact_name"),
        emergencyContactPhone = getString("emergency_contact_phone")
    )

    // Changes the password only if it is still the old one. Returns false if somebody else was first.
    fun replacePasswordHash(accountId: Long, oldHash: String, newHash: String): Boolean = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("UPDATE accounts SET password_hash = ? WHERE id = ? AND password_hash = ?").use { stmt ->
            stmt.setString(1, newHash)
            stmt.setLong(2, accountId)
            stmt.setString(3, oldHash)
            stmt.executeUpdate() == 1
        }
    }
}
