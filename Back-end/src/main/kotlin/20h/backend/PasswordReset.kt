package Functions

import Classes.PasswordResetResult
import Email.emailSender
import Repository.AccountRepository
import Repository.PasswordResetRepository
import Security.KnownPhones
import Security.LoginLimiter
import Security.PasswordHasher
import Security.SessionStore
import Security.hashToken
import Security.isStrongPassword
import java.security.SecureRandom
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// No I, O, 0 and 1, because they look too much alike
private const val CODE_CHARACTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
private const val CODE_LENGTH = 12
private const val CODE_VALID_MINUTES = 15L
private val random = SecureRandom()

// 32 characters and 12 places: far too many possibilities to guess, even without a limit on tries.
// A limit would be dangerous here: a hacker could use up the tries, and then the real owner is blocked.
internal fun newCode(): String = String(CharArray(CODE_LENGTH) { CODE_CHARACTERS[random.nextInt(CODE_CHARACTERS.length)] }) //changed to internal bc invite code needs it

// People may type it in small letters, with or without the dashes
internal fun cleanCode(code: String): String = code.filter { it.isLetterOrDigit() }.uppercase() //changed to internal bc invite code needs it

// Step 1: emails a code. Returns nothing on purpose: the app ALWAYS says
// "If this account exists, we've sent a code", so nobody learns who has an account.
// The real work happens in the background. Otherwise a known email would take longer (same problem as issue #62).
fun requestPasswordReset(user_given_email: String) {
    val email = cleanEmail(user_given_email)
    if (!LoginLimiter.allowTry("reset-request:$email")) return      // don't flood someone's inbox
    BackgroundWork.searches.start("send reset code") { sendResetCode(email) } // Starts a Thread so you cant see the waiting time if its a real Email
}

private fun sendResetCode(email: String) {
    val account = AccountRepository.findByEmail(email) ?: return
    val code = newCode()
    val now = LocalDateTime.now(ZoneOffset.UTC)

    PasswordResetRepository.deleteExpired(account.id, now)
    PasswordResetRepository.save(account.id, hashToken(code), now.plusMinutes(CODE_VALID_MINUTES))
    BackgroundWork.emails.start("send reset code email") {
        emailSender.send(
            to = account.email,
            subject = "Your 20h code",
            text = "Your code to choose a new password is: ${code.chunked(4).joinToString("-")}\n" +
                    "It works for $CODE_VALID_MINUTES minutes.\n\n" +
                    "Wasn't this you? Then ignore this email and never share the code."
        )
    }
}

// Step 2: checks the code and saves the new password
fun resetPassword(user_given_email: String, user_given_code: String, new_password: String): PasswordResetResult {
    val email = cleanEmail(user_given_email)

    // First, so a weak password doesn't use up the code
    if (!isStrongPassword(new_password.toCharArray(), email)) return PasswordResetResult.WEAK_PASSWORD

    // Searches for the CODE and not for the email. So a wrong code gives no clue about whether the email exists
    val codeHash = hashToken(cleanCode(user_given_code))
    val accountId = PasswordResetRepository.findAccountId(codeHash, LocalDateTime.now(ZoneOffset.UTC)) ?: return PasswordResetResult.WRONG_CODE
    val account = AccountRepository.findById(accountId) ?: return PasswordResetResult.WRONG_CODE
    if (cleanEmail(account.email) != email) return PasswordResetResult.WRONG_CODE       // a code of another account
    if (!PasswordResetRepository.use(accountId, codeHash)) return PasswordResetResult.WRONG_CODE

    AccountRepository.updatePasswordHash(account.id, PasswordHasher.hash(new_password.toCharArray()))
    PasswordResetRepository.deleteAll(account.id)       // the other codes stop working too
    lockOutEveryoneElse(account.id)
    sendPasswordChangedEmail(account.email)

    // Not logged in yet, but this phone is known now. So a hacker can't block the login that comes next.
    return PasswordResetResult.PASSWORD_CHANGED(KnownPhones.remember(account.id))
}

// After every password change: ends all sessions and forgets all known phones.
// keepPhone is the phone that made the change.
// Does NOT cancel open reset codes. A hacker who is logged in could change the password again and again,
// and cancel every code the owner asks for. Those codes only go to the owner's inbox, so they are safe.
internal fun lockOutEveryoneElse(accountId: Long, keepPhone: String? = null) {
    SessionStore.endAllSessionsForUser(accountId.toInt())
    KnownPhones.forgetAll(accountId, except = keepPhone)
}

// Important: Ben must get this warning. It can't be flooded, because you only get here with the right code or password
internal fun sendPasswordChangedEmail(email: String) {
    BackgroundWork.importantEmails.start("send password changed email") {
        emailSender.send(
            to = email,
            subject = "Your 20h password was changed",
            text = "Your password was just changed, and you are logged out everywhere.\n\n" +
                    "Wasn't this you? Choose a new password right away with \"Forgot password\" in the app."
        )
    }
}

// After a login with the right password on a phone we don't know yet.
// At most 5 per 15 minutes: a hacker who knows the password could log in again and again to flood the inbox.
// The first warnings always arrive, only the extra ones are skipped.
internal fun sendNewPhoneEmail(accountId: Long, email: String) {
    if (!LoginLimiter.allowTry("new-phone-email:$accountId")) return
    val time = LocalDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("d MMMM 'at' HH:mm", Locale.ENGLISH))
    BackgroundWork.importantEmails.start("send new phone email") {
        emailSender.send(
            to = email,
            subject = "New login to your 20h account",
            text = "Someone just logged in to your account on a new phone, on $time (UTC).\n\n" +
                    "Was this you? Then you don't have to do anything.\n" +
                    "Wasn't this you? Choose a new password right away with \"Forgot password\" in the app. That logs everyone out."
        )
    }
}