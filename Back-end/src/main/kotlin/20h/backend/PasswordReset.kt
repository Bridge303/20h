package Functions

import Classes.PasswordResetResult
import Email.emailSender
import Repository.AccountRepository
import Repository.PasswordResetRepository
import Security.LoginLimiter
import Security.PasswordHasher
import Security.SessionStore
import Security.isStrongPassword
import java.security.SecureRandom
import java.time.LocalDateTime
import java.time.ZoneOffset

private const val CODE_LENGTH = 8
private const val CODE_VALID_MINUTES = 15L
private val random = SecureRandom()

// Checked when there is no code, so that takes just as long as a wrong code
private val NO_CODE_HASH = PasswordHasher.hash(newCode().toCharArray())

private fun newCode(): String = String(CharArray(CODE_LENGTH) { '0' + random.nextInt(10) }) // The "0" is there to make the number->characters to form a string

// Step 1: emails a code. Returns nothing on purpose: the app ALWAYS says
// "If this account exists, we've sent a code", so nobody learns who has an account.
// The real work happens in the background. Otherwise a known email would take longer (same problem as issue #62).
fun requestPasswordReset(user_given_email: String) {
    val email = cleanEmail(user_given_email)
    if (!LoginLimiter.allowTry("reset-request:$email")) return      // don't flood someone's inbox
    BackgroundWork.start("send reset code") { sendResetCode(email) } // Starts a Thread so you cant see the waiting time if its a real Email
}

private fun sendResetCode(email: String) {
    val account = AccountRepository.findByEmail(email) ?: return
    val code = newCode()
    val expiresAt = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(CODE_VALID_MINUTES)

    PasswordResetRepository.save(account.id, PasswordHasher.hash(code.toCharArray()), expiresAt)
    emailSender.send(
        to = account.email,
        subject = "Your 20h code",
        text = "Your code to choose a new password is: ${code.chunked(4).joinToString(" ")}\n" +
                "It works for $CODE_VALID_MINUTES minutes.\n\n" +
                "Wasn't this you? Then ignore this email and never share the code."
    )
}

// Step 2: checks the code and saves the new password
fun resetPassword(user_given_email: String, user_given_code: String, new_password: String): PasswordResetResult {
    val email = cleanEmail(user_given_email)
    val code = user_given_code.filterNot { it.isWhitespace() }

    // First, so a weak password doesn't cost a try
    if (!isStrongPassword(new_password.toCharArray(), email)) return PasswordResetResult.WEAK_PASSWORD

    // Counted per email and not per code: asking for a new code doesn't give new tries
    if (!LoginLimiter.allowTry("reset-code:$email")) return PasswordResetResult.TOO_MANY_TRIES

    // An unknown email does exactly the same work as a known one, so it takes just as long (account 0 never exists)
    val account = AccountRepository.findByEmail(email)  // Delay for search is minimal when Hit Or Miss so no worries about a leak here
    val codeHash = PasswordResetRepository.findCodeHash(account?.id ?: 0, LocalDateTime.now(ZoneOffset.UTC))
    val codeIsRight = PasswordHasher.verify(code.toCharArray(), codeHash ?: NO_CODE_HASH)
    if (account == null || codeHash == null || !codeIsRight) return PasswordResetResult.WRONG_CODE
    if (!PasswordResetRepository.use(account.id, codeHash)) return PasswordResetResult.WRONG_CODE

    AccountRepository.updatePasswordHash(account.id, PasswordHasher.hash(new_password.toCharArray()))
    SessionStore.endAllSessionsForUser(account.id.toInt())          // also logs out a hacker
    LoginLimiter.reset("reset-code:$email")
    LoginLimiter.reset(email)                                       // too many wrong logins? You can log in again now

    BackgroundWork.start("send password changed email") {
        emailSender.send(
            to = account.email,
            subject = "Your 20h password was changed",
            text = "Your password was just changed, and you are logged out everywhere.\n\n" +
                    "Wasn't this you? Choose a new password right away with \"Forgot password\" in the app."
        )
    }
    return PasswordResetResult.PASSWORD_CHANGED
}
