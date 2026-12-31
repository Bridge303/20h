package Repository

import java.time.LocalDateTime

data class InviteCodeRow(
    val accountId: Long,
    val codeHash: String,
    val ownerRole: OwnerRole,
    val expiresAt: LocalDateTime,
)