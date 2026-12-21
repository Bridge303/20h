package Repository

import Database.DatabaseConnection
import java.sql.ResultSet
import java.sql.Statement

// The only place that runs SQL on the `accounts` table.
object AccountRepository {

    private const val COLUMNS =
        "id, name, email, phone, password_hash, is_child, emergency_contact_name, emergency_contact_phone"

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

    // INSERT a new account and return its new id.
    fun create(name: String, email: String, phone: String, passwordHash: String, isChild: Boolean): Long {
        val sql = "INSERT INTO accounts (name, email, phone, password_hash, is_child) VALUES (?, ?, ?, ?, ?)"

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { stmt ->
                stmt.setString(1, name)
                stmt.setString(2, email)
                stmt.setString(3, phone)
                stmt.setString(4, passwordHash)
                stmt.setBoolean(5, isChild)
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
        isChild = getBoolean("is_child"),
        emergencyContactName = getString("emergency_contact_name"),
        emergencyContactPhone = getString("emergency_contact_phone")
    )
}