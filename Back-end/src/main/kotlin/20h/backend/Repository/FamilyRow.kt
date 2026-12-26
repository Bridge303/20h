package Repository

import java.time.LocalDateTime

data class FamilyRow(
    val id: Long,
    val childAccountId: Long,
    val inactivityThresholdHours: Int,
    val createdAt:  LocalDateTime
)