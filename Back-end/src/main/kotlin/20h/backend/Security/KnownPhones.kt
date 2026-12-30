package Security

import Repository.KnownPhoneRepository
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

// Remembers which phones someone really logged in with. Each known phone gets its own login tries,
// so a stranger who types wrong passwords for Ben's email can't block Ben on his own phone.
//
// The phone keeps a long random "phone token". It does NOT log you in: you always still need the password.
object KnownPhones {
    private const val TOKEN_BYTES = 32
    private val random = SecureRandom()

    // Only call this after a correct login or password reset. Returns the token that the phone has to keep.
    fun remember(accountId: Long): String {
        val bytes = ByteArray(TOKEN_BYTES).also { random.nextBytes(it) }
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        KnownPhoneRepository.save(accountId, hashToken(token))
        return token
    }

    fun isKnown(accountId: Long, phoneToken: String): Boolean =
        KnownPhoneRepository.exists(accountId, hashToken(phoneToken))

    fun forget(accountId: Long, phoneToken: String) = KnownPhoneRepository.delete(accountId, hashToken(phoneToken))

    // After a password change: also a hacker's phone is a stranger again. "except" is the phone that made the change.
    fun forgetAll(accountId: Long, except: String? = null) =
        KnownPhoneRepository.deleteAll(accountId, except?.let { hashToken(it) } ?: "")
}

// A fast hash, ONLY for long random tokens and codes. Nobody can guess those.
// Passwords can be guessed, so those always need PasswordHasher.
fun hashToken(token: String): String =
    MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }
