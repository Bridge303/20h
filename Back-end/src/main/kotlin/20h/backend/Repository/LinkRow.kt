package Repository

import java.time.LocalDateTime

enum class statusEnum {
    pending,
    accepted
}

data class LinkRow(
    val supervisorId: Long,
    val supervisedId: Long,
    val requestedBy: Long,
    val status: statusEnum,
    val canSeeLocation: Boolean,
    val getsAlerts: Boolean,
    val inactivityThreshold: Int,
    val requestedAt: LocalDateTime,
    val acceptedAt: LocalDateTime?
)