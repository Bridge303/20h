package Repository

import java.time.LocalDateTime

// One row of the `location` table, as a Kotlin object.
data class LocationRow(
    val id: Long,
    val accountId: Long,
    val latitude: Double,
    val longitude: Double,
    val errorRadius: Int?,
    val recordedAt: LocalDateTime
)