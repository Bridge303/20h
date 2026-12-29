package Security

import kotlin.text.toSet

private const val MIN_LENGTH = 12
private const val MAX_LENGTH = 128

// Passwords that are long enough, but still easy to guess
private val COMMON_PASSWORDS: Set<String> by lazy {
    object {}.javaClass.getResourceAsStream("/common-passwords.txt")!!
        .bufferedReader()
        .useLines { lines ->
            lines.map { it.trim().lowercase() }
                .filter { it.length >= MIN_LENGTH }
                .toSet()
        }
}

fun isStrongPassword(password: CharArray, email: String): Boolean {
    if (password.size < MIN_LENGTH) return false
    if (password.size > MAX_LENGTH) return false

    if (password.toSet().size < 5) return false

    val text = password.concatToString().lowercase()
    if (text in COMMON_PASSWORDS) return false
    if (text == email.lowercase()) return false

    return true
}