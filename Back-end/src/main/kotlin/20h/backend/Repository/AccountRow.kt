package Repository

// One row of the `accounts` table, as a Kotlin object.
data class AccountRow(
    val id: Long,
    val name: String,
    val email: String,
    val phone: String,
    val passwordHash: String,
    val isChild: Boolean,
    val emergencyContactName: String?,
    val emergencyContactPhone: String?
)