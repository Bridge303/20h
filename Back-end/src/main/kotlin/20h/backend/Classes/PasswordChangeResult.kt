package Classes
// CHANGING = Knowing current password 
enum class PasswordChangeResult(val message: String, val httpStatus: Int) {
    PASSWORD_CHANGED("Your password is changed, please log in again", 200),
    WRONG_PASSWORD("Your current password is incorrect", 403),      // not 401: the user IS logged in
    WEAK_PASSWORD("Use at least 12 characters, and not a common password", 400),
    TOO_MANY_TRIES("Too many tries, please wait 15 minutes", 429),
    ACCOUNT_NOT_FOUND("This account doesn't exist anymore", 404)
}
