package Functions

import Classes.InviteCodeResult
import Repository.InviteCodeRepository
import Repository.LinkRepository
import Repository.OwnerRole
import Security.LoginLimiter
import Security.Session
import Security.hashToken
import io.ktor.server.application.InvalidBodyException
import java.sql.SQLIntegrityConstraintViolationException
import java.time.LocalDateTime
import java.time.ZoneOffset


fun createInviteCode(ownerRole: OwnerRole, session: Session, automaticRefresh: Boolean = false): String {
    val code = newCode()
    val me = session.user_ID.toLong()
    val now = LocalDateTime.now(ZoneOffset.UTC)
    val expiry = now.plusMinutes(15)

    if (automaticRefresh) {
        InviteCodeRepository.removeExpiredCodes(me, now)
        InviteCodeRepository.shortenCodes(me, now.plusSeconds(10))
    }
    else {
        InviteCodeRepository.removeAllCodes(me)
    }

    InviteCodeRepository.save(me, hashToken(code), ownerRole, expiry)
    return code
}

fun useInviteCode(typed_code: String, session: Session): InviteCodeResult {
    val me = session.user_ID.toLong()
    if (!LoginLimiter.allowTry("invite-code:$me")) return InviteCodeResult.TOO_MANY_TRIES // $me -> gives the value of the variable me
    val hash = hashToken(cleanCode(typed_code))
    val now = LocalDateTime.now(ZoneOffset.UTC)
    val row = InviteCodeRepository.findInviteCode(hash, now) ?: return InviteCodeResult.WRONG_CODE
    val supervised = if (row.ownerRole == OwnerRole.supervised) row.accountId else me
    val supervisor = if (row.ownerRole == OwnerRole.supervised) me else row.accountId

    if (row.accountId == me) {return InviteCodeResult.OWN_CODE}

    if (!InviteCodeRepository.use(hash)) return InviteCodeResult.WRONG_CODE

    try{LinkRepository.request(supervisor, supervised, me)}
    catch (e: SQLIntegrityConstraintViolationException) { return  InviteCodeResult.ALREADY_LINKED }

    return InviteCodeResult.REQUEST_SENT
}