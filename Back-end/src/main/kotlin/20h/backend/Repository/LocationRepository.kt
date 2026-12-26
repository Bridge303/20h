package Repository

import Database.DatabaseConnection
import java.sql.ResultSet
import java.sql.Statement
import java.time.LocalDateTime

object LocationRepository {

    private const val COLUMNS =
        "id, account_id, latitude, longitude, error_radius_m, recorded_at"

    fun findById(id: Long): LocationRow? = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM locations WHERE id = ?").use { st ->
            st.setLong(1, id)
            st.executeQuery().use { rs -> if (rs.next()) rs.toLocationRow() else null }
        }
    }

    fun findByAccountId(accountId: Long): LocationRow? = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM locations WHERE account_id = ? ORDER BY recorded_at DESC LIMIT 1").use { st ->
            st.setLong(1, accountId)
            st.executeQuery().use { rs -> if (rs.next()) rs.toLocationRow() else null }
        }
    }

    fun create(accountId: Long, latitude: Double, longtitude: Double, errorRadius: Int?, recordedAt: LocalDateTime): Long {
        val sql = "INSERT INTO locations (account_id, latitude, longitude, error_radius_m, recorded_at) VALUES (?, ?, ?, ?, ?)"

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { stmt ->
                stmt.setLong(1, accountId)
                stmt.setDouble(2, latitude)
                stmt.setDouble(3, longtitude)
                stmt.setObject(4, errorRadius)
                stmt.setObject(5, recordedAt)
                stmt.executeUpdate()
                stmt.generatedKeys.use { keys ->
                    keys.next()
                    keys.getLong(1) // double check
                }
            }
        }
    }

    // Turns the CURRENT row of a result into an AccountRow. Shared by every SELECT above.
    private fun ResultSet.toLocationRow() = LocationRow(
        id = getLong("id"),
        accountId = getLong("account_id"),
        latitude = getDouble("latitude"),
        longitude = getDouble("longitude"),
        errorRadius = getInt("error_radius_m").takeUnless { wasNull() },
        recordedAt = getObject("recorded_at", LocalDateTime::class.java)
    )
}