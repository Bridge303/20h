package Repository

import Database.DatabaseConnection
import java.sql.ResultSet
import java.time.LocalDateTime

object LinkRepository {

    private const val COLUMNS =
        "supervisor_id, supervised_id, requested_by, status, can_see_location, gets_alerts, inactivity_threshold_hours, requested_at, accepted_at"

    fun findSupervisorsOf(supervisedId: Long): List<LinkRow> = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM links WHERE supervised_id = ? AND status = 'accepted'").use { st ->
            st.setLong(1, supervisedId)
            st.executeQuery().use { rs ->
                val links = mutableListOf<LinkRow>()
                while (rs.next()) links.add(rs.toLinkRow())
                links
            }
        }
    }

    // Requests this person still has to answer
    fun findPendingFor(accountId: Long): List<LinkRow> = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM links WHERE status = 'pending' AND (supervisor_id = ? OR supervised_id = ?) AND requested_by <> ?").use { st ->
            st.setLong(1, accountId)
            st.setLong(2, accountId)
            st.setLong(3, accountId) //<> is not equal to in SQL.
            st.executeQuery().use { rs ->
                val links = mutableListOf<LinkRow>()
                while (rs.next()) links.add(rs.toLinkRow())
                links
            }
        }
    }

    // Saves a new link request. It stays pending until the other person accepts.
    fun request(supervisorId: Long, supervisedId: Long, requestedBy: Long) {
        require(supervisorId != supervisedId) { "You can't supervise yourself" }
        require(requestedBy == supervisorId || requestedBy == supervisedId) { "Only one of the two people can request this link" }

        val sql = "INSERT INTO links (supervisor_id, supervised_id, requested_by) VALUES (?, ?, ?)"

        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, supervisorId)
                stmt.setLong(2, supervisedId)
                stmt.setLong(3, requestedBy)
                stmt.executeUpdate()
            }
        }
    }

    // Accepts a pending request. Returns false if there was nothing to accept.
    fun accept(supervisorId: Long, supervisedId: Long, acceptedBy: Long): Boolean {
        require(acceptedBy == supervisorId || acceptedBy == supervisedId) { "Only one of the two people can accept this link" }

        val sql = "UPDATE links SET status = 'accepted', accepted_at = CURRENT_TIMESTAMP " +
                "WHERE supervisor_id = ? AND supervised_id = ? AND status = 'pending' AND requested_by <> ?" // makes sure that the user can't accept his own request.

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, supervisorId)
                stmt.setLong(2, supervisedId)
                stmt.setLong(3, acceptedBy)
                stmt.executeUpdate() == 1
            }
        }
    }

    // True only if the link is accepted AND location sharing is turned on.
    fun canSeeLocation(supervisorId: Long, supervisedId: Long): Boolean = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT 1 FROM links WHERE supervisor_id = ? AND supervised_id = ? AND status = 'accepted' AND can_see_location = 1").use { st ->
            st.setLong(1, supervisorId)
            st.setLong(2, supervisedId)
            st.executeQuery().use { rs -> rs.next() }
        }
    }

    fun setLocationSharing(supervisorId: Long, supervisedId: Long, changedBy: Long, enabled: Boolean): Boolean {
        require(changedBy == supervisedId) { "Only the supervised user can turn location sharing on" }

        val sql = "UPDATE links SET can_see_location = ? WHERE supervisor_id = ? AND supervised_id = ? AND status = 'accepted'"

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setBoolean(1, enabled)
                stmt.setLong(2, supervisorId)
                stmt.setLong(3, supervisedId)
                stmt.executeUpdate() == 1
            }
        }
    }

    //remove link
    fun remove(supervisorId: Long, supervisedId: Long, removedBy: Long): Boolean {
        require(removedBy == supervisorId || removedBy == supervisedId) { "Only one of the two people can remove this link" }

        val sql = "DELETE FROM links WHERE supervisor_id = ? AND supervised_id = ?"

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, supervisorId)
                stmt.setLong(2, supervisedId)
                stmt.executeUpdate() == 1
            }
        }
    }

    // Changes after how many hours without movement this supervisor gets an alert.
    fun setInactivityThreshold(supervisorId: Long, supervisedId: Long, changedBy: Long, hours: Int): Boolean {
        require(changedBy == supervisorId) { "Only the supervisor can change the hours" }
        require(hours in 1..72) { "Hours must be between 1 and 72" }

        val sql = "UPDATE links SET inactivity_threshold_hours = ? WHERE supervisor_id = ? AND supervised_id = ? AND status = 'accepted'"

        return DatabaseConnection.withConnection { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setInt(1, hours)
                stmt.setLong(2, supervisorId)
                stmt.setLong(3, supervisedId)
                stmt.executeUpdate() == 1
            }
        }
    }

    private fun ResultSet.toLinkRow() = LinkRow(
        supervisorId = getLong("supervisor_id"),
        supervisedId = getLong("supervised_id"),
        requestedBy = getLong("requested_by"),
        status = LinkStatus.valueOf(getString("status")),
        canSeeLocation = getBoolean("can_see_location"),
        getsAlerts = getBoolean("gets_alerts"),
        inactivityThreshold = getInt("inactivity_threshold_hours"),
        requestedAt = getObject("requested_at", LocalDateTime::class.java),
        acceptedAt = getObject("accepted_at", LocalDateTime::class.java)
    )
}