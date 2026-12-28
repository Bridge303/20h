package Classes
import Functions.*
import Security.PasswordHasher
import Security.Session
import Security.SessionStore


sealed class UserLoginResult(val message: String, val httpStatus: Int) {
    data class USER_LOGIN_SUCCES(val token: String) : UserLoginResult("Login successful", 200)   // carries the token
    object INVALID_CREDENTIALS : UserLoginResult("Email or password is incorrect", 401)     // no extra data needed
    object TOO_MANY_TRIES : UserLoginResult("Too many tries, please wait 15 minutes", 429)
}

enum class UserSignUpResult(val message: String, val httpStatus: Int) {
    USER_SIGNUP_SUCCES("Account created", 201),
    INVALID_NAME("Please enter your name", 400),
    INVALID_EMAIL("This email address doesn't look right", 400),
    INVALID_PHONE("This phone number doesn't look right", 400),
    WEAK_PASSWORD("Use at least 12 characters, and not a common password", 400),
    EMAIL_ALREADY_TAKEN("This email address is already in use", 409)
}

enum class ConnectionStatus {
    CONNECTED,
    DISCONNECTED,
    PENDING,
    UNKNOWN
}
                      
class User(
                var name : String,
                var user_name : String,
                password_hash : String,
                var email : String,
                var phone_number : String,
                val user_ID : Int,
                ) 
{
    private val my_emergency_contacts : MutableList<User> = mutableListOf()
        val emergency_contacts : List<User> get() = my_emergency_contacts.toList()

    private val my_familys : MutableList<FamilyTree> = mutableListOf()
        val familys : List<FamilyTree> get() = my_familys.toList()

   // Can be read (to save in the database) but only changed through changeUserPassword()
    var password_hash : String = password_hash
        private set

    init { println("Your account has been made! Hello $user_name!")}

    // two User objects are the same person if they have the same user_ID,
    // also when they were loaded from the database at different moments.
    override fun equals(other: Any?): Boolean = other is User && other.user_ID == user_ID
    override fun hashCode(): Int = user_ID.hashCode()

    // an action on this account is only allowed with THIS user's own session
    fun isOwnSession(session : Session) : Boolean = session.user_ID == user_ID

    
    // simple User user_name change
    fun changeUserName(given_user_name : String) { 
        user_name = given_user_name
        println("Your user name is now $given_user_name")
    }

   // check the current password, store only the new hash, and log out everywhere
    fun changeUserPassword(current_password : CharArray, new_password : CharArray, session : Session) : Boolean {
        if (!isOwnSession(session)) { println("You can only change your own password."); return false }
        if (!PasswordHasher.verify(current_password, password_hash)) { println("Current password is wrong."); return false }
        password_hash = PasswordHasher.hash(new_password)
        SessionStore.endAllSessionsForUser(user_ID)
        return true
    }

    fun changeUserEmail(){

    }

    fun changeUserPhoneNumber(){

    }

    fun acceptInviteToFamilyTree(given_familytree : FamilyTree, session : Session) : FamilyActionResult {
        if (!isOwnSession(session)) return FamilyActionResult.UNAUTHORIZED
        val result = given_familytree.acceptInvite(session)
        if (result == FamilyActionResult.SUCCESS) my_familys.add(given_familytree)
        return result
    }

}
