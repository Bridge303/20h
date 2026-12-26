package Repository

import Database.DatabaseConnection
import java.sql.ResultSet
import java.sql.Statement
import java.time.LocalDateTime
import kotlin.use

object Families {

    private const val COLUMNSFamily =
        "id, child_account_id, inactivity_threshold_hours, created_at"
    private const val COLUMNS_f_Parent =
        "family_id, parent_account_id, status, requested_at, accepted_at"

    fun create(accountId: Long, latitude: Double, longtitude: Double, errorRadius: Int?, recordedAt: LocalDateTime): Long { //STILL NEEDS TO BE CHANGED
        val sql = "INSERT INTO family (account_id, latitude, longitude, error_radius_m, recorded_at) VALUES (?, ?, ?, ?, ?)"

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
    private fun ResultSet.toFamilyRow() = FamilyRow(
        id = getLong("id"),
        accountId = getLong("account_id"),
        latitude = getDouble("latitude"),
        longitude = getDouble("longitude"),
        errorRadius = getInt("error_radius_m").takeUnless { wasNull() },
        recordedAt = getObject("recorded_at", LocalDateTime::class.java)
    )

    private fun ResultSet.toFamilyParentRow() = FamilyParentRow(
        id = getLong("id"),
        accountId = getLong("account_id"),
        latitude = getDouble("latitude"),
        longitude = getDouble("longitude"),
        errorRadius = getInt("error_radius_m").takeUnless { wasNull() },
        recordedAt = getObject("recorded_at", LocalDateTime::class.java)
    )
}