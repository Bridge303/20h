package Repository

import java.time.LocalDateTime

enum class statusEnum {
    pending,
    accepted
}

data class FamilyParentRow(
    val familyId: Long,
    val parentAccountId: Long,
    val status: statusEnum,
    val requestedAt: LocalDateTime,
    val acceptedAt: LocalDateTime?
)