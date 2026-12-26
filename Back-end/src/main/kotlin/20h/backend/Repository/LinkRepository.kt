package Repository

import Database.DatabaseConnection
import java.sql.ResultSet
import java.sql.Statement
import java.time.LocalDateTime

object LinkRepository {

    private const val COLUMNS =
        "supervisor_id, supervised_id, requested_by, status, can_see_location, gets_alerts, inactivity_threshold_hours, requested_at, accepted_at"

    fun findById(id: Long): LinkRow? = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM links WHERE id = ?").use { st ->
            st.setLong(1, id)
            st.executeQuery().use { rs -> if (rs.next()) rs.toLinkRow() else null }
        }
    }

    fun findSupervisorsOf(supervisedId: Long): List<LinkRow> = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM links WHERE supervisor_id ").use { st ->
            st.setLong(1, supervisedId)
            st.executeQuery().use { rs ->
                val links = mutableListOf<LinkRow>()
                while (rs.next()) links.add()
                links
            }
        }
    }

    fun create(supervisorId: Long, supervisedId: Long, requestedBy: Long, status: statusEnum, canSeeLocation: Boolean, getsAlerts: Boolean, inactivityThreshold: Int, requestedAt: LocalDateTime, acceptedAt: LocalDateTime?): Long {
        val sql = "INSERT INTO links (supervisor_id, supervised_id, requested_by, status, can_see_location, gets_alerts, inactivity_threshold_hours, requested_at, accepted_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)"

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { stmt ->
                stmt.setLong(1, supervisorId)
                stmt.setLong(2, supervisedId)
                stmt.setLong(3, requestedBy)
                stmt.setObject(4, status)
                stmt.setBoolean(5, canSeeLocation)
                stmt.setBoolean(6, getsAlerts)
                stmt.setInt(7, inactivityThreshold)
                stmt.setObject(8, requestedAt)
                stmt.setObject(9, acceptedAt)
                stmt.executeUpdate()
                stmt.generatedKeys.use { keys ->
                    keys.next()
                    keys.getLong(1) // double check
                }
            }
        }
    }

    // Turns the CURRENT row of a result into an AccountRow. Shared by every SELECT above.
    private fun ResultSet.toLinkRow() = LinkRow(
        supervisorId = getLong("supervisor_id"),
        supervisedId = getLong("supervised_id"),
        requestedBy = getLong("requested_by"),
        status = statusEnum.valueOf(getString("status")),
        canSeeLocation = getBoolean("can_see_location"),
        getsAlerts = getBoolean("gets_alerts"),
        inactivityThreshold = getInt("inactivity_threshold_hours"),
        requestedAt = getObject("recorded_at", LocalDateTime::class.java),
        acceptedAt = getObject("recorded_at", LocalDateTime::class.java)
    )
}