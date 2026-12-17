package Security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// FIX 4: Passwords are never stored or kept in memory as plain text.
// We only store a salted, slow hash. PBKDF2 is built into Java, so no extra library is needed.
// (Argon2 or bcrypt are also fine choices if the team prefers adding a library later.)
//
// Stored format (fits in the varchar(255) `password_hash` column):
//   pbkdf2_sha256$<iterations>$<salt base64>$<hash base64>
object PasswordHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 600_000      // OWASP recommendation for PBKDF2-HMAC-SHA256
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private const val PREFIX = "pbkdf2_sha256"

    private val random = SecureRandom()

    // Use at sign-up and when a user changes their password
    fun hash(password: CharArray): String {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val hash = derive(password, salt, ITERATIONS)
        val b64 = Base64.getEncoder()
        return "$PREFIX\$$ITERATIONS\$${b64.encodeToString(salt)}\$${b64.encodeToString(hash)}"
    }

    // Use at login. Returns false for a wrong password or a malformed stored hash.
    fun verify(password: CharArray, stored: String): Boolean {
        val parts = stored.split("$")
        if (parts.size != 4 || parts[0] != PREFIX) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        return try {
            val salt = Base64.getDecoder().decode(parts[2])
            val expected = Base64.getDecoder().decode(parts[3])
            val actual = derive(password, salt, iterations)
            MessageDigest.isEqual(expected, actual)   // constant-time compare
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    private fun derive(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
