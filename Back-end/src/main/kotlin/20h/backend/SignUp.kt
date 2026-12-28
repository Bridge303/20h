package Functions

import Classes.UserSignUpResult
import Repository.AccountRepository
import Security.PasswordHasher
import java.sql.SQLIntegrityConstraintViolationException

private const val MAX_NAME_LENGTH = 100         // same as in schema.sql
private const val MAX_EMAIL_LENGTH = 254        // same as in schema.sql
private const val MIN_PASSWORD_LENGTH = 12
private const val MAX_PASSWORD_LENGTH = 128     // nobody can keep the server busy with a giant password

private val EMAIL_SHAPE = Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""")
private val PHONE_SHAPE = Regex("""\+?[0-9]{8,15}""")

// Long enough, but the first ones an attacker tries. Add more here.
private val COMMON_PASSWORDS = setOf(
    "123456789012", "1234567890123", "password1234", "password12345",
    "qwertyuiop12", "wachtwoord12", "wachtwoord123", "welkom123456", "welcome12345"
)

// login() must use this too, otherwise Ben@Mail.com and ben@mail.com don't match
fun cleanEmail(email: String): String = email.trim().lowercase()

// Removes what people type to make a number readable: +32 470/12.34-56 -> +32470123456
fun cleanPhone(phone: String): String = phone.filterNot { it.isWhitespace() || it in "-./()" }

fun isValidName(name: String): Boolean =
    name.isNotBlank() && name.length <= MAX_NAME_LENGTH && name.none { it.isISOControl() }

fun isValidEmail(email: String): Boolean =
    email.length <= MAX_EMAIL_LENGTH && EMAIL_SHAPE.matches(email)

fun isValidPhone(phone: String): Boolean = PHONE_SHAPE.matches(phone)

fun isStrongPassword(password: String, email: String): Boolean {
    if (password.length !in MIN_PASSWORD_LENGTH..MAX_PASSWORD_LENGTH) return false
    if (password.toSet().size < 5) return false                     // aaaaaaaaaaaa, 121212121212
    val lower = password.lowercase()
    return lower !in COMMON_PASSWORDS && lower != email
}

// Makes a new account. The app logs in with login() afterwards to get a token.
// TODO before real users: confirm the email address, and limit how often someone can try this
fun signUp(name: String, email: String, phone: String, password: String): UserSignUpResult {
    val clean_name = name.trim()
    val clean_email = cleanEmail(email)
    val clean_phone = cleanPhone(phone)

    if (!isValidName(clean_name)) return UserSignUpResult.INVALID_NAME
    if (!isValidEmail(clean_email)) return UserSignUpResult.INVALID_EMAIL
    if (!isValidPhone(clean_phone)) return UserSignUpResult.INVALID_PHONE
    if (!isStrongPassword(password, clean_email)) return UserSignUpResult.WEAK_PASSWORD

    val password_hash = PasswordHasher.hash(password.toCharArray())     // slow on purpose, so only after the checks

    return try {
        AccountRepository.create(clean_name, clean_email, clean_phone, password_hash)
        UserSignUpResult.USER_SIGNUP_SUCCES
    } catch (e: SQLIntegrityConstraintViolationException) {
        // The database only allows each email once, also when two people sign up at the same moment
        UserSignUpResult.EMAIL_ALREADY_TAKEN
    }
}
