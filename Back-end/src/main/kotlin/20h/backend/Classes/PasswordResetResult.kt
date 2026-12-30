package Classes
//RESET = Changing password when not knowing the current one and needing to prove with a code from email
sealed class PasswordResetResult(val message: String, val httpStatus: Int) {
    // The phone must keep this phoneToken and send it along when logging in
    data class PASSWORD_CHANGED(val phoneToken: String) : PasswordResetResult("Your password is changed, please log in", 200)
    object WRONG_CODE : PasswordResetResult("This code is wrong or expired", 400)       // also for unknown emails, so nobody learns who has an account
    object WEAK_PASSWORD : PasswordResetResult("Use at least 12 characters, and not a common password", 400)
}
