package Repository

import java.time.LocalDateTime

data class LinkRow(
    val supervisorId: Long,
    val supervisedId: Long,
    val requestedBy: Long,
    val status: LinkStatus,
    val canSeeLocation: Boolean,
    val getsAlerts: Boolean,
    val inactivityThreshold: Int,
    val requestedAt: LocalDateTime,
    val acceptedAt: LocalDateTime?
)