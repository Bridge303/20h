package Classes

enum class PasswordResetResult(val message: String, val httpStatus: Int) {
    PASSWORD_CHANGED("Your password is changed, please log in", 200),
    WRONG_CODE("This code is wrong or expired", 400),       // also for unknown emails, so nobody learns who has an account
    WEAK_PASSWORD("Use at least 12 characters, and not a common password", 400),
    TOO_MANY_TRIES("Too many tries, please wait 15 minutes", 429)
}
