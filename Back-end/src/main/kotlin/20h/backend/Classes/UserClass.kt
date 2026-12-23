package Classes
import Functions.*
import Security.PasswordHasher
import Security.Session
import Security.SessionStore


sealed class UserLoginResult(val message: String, val httpStatus: Int) {
    data class USER_LOGIN_SUCCES(val token: String) : UserLoginResult("Login successful", 200)   // carries the token
    object INVALID_CREDENTIALS : UserLoginResult("Email or password is incorrect", 401)     // no extra data needed
}

enum class UserSignUpResult {
    USERNAME_ALREADY_IN_USE,
    USERNAME_NOT_ACCEPTED, // = forbidden signs like |,&,?,!,+ to not mess up the code ???
    EMAIL_ALREADY_TAKEN,
    WEAK_PASSWORD,
    EMAIL_DOESNT_EXIST,
    USER_SIGNUP_SUCCES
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
                var emergency_contacts : MutableList<User> = mutableListOf(),
                var latest_locations_list : MutableList<Location> = mutableListOf(),
                var familys : MutableList<FamilyTree> = mutableListOf()
                ) 
{
   // Can be read (to save in the database) but only changed through changeUserPassword()
    var password_hash : String = password_hash
        private set

    init { println("Your account has been made! Hello $user_name!")}

    // FIX 5: two User objects are the same person if they have the same user_ID,
    // also when they were loaded from the database at different moments.
    override fun equals(other: Any?): Boolean = other is User && other.user_ID == user_ID
    override fun hashCode(): Int = user_ID.hashCode()

    // FIX 2: an action on this account is only allowed with THIS user's own session
    fun isOwnSession(session : Session) : Boolean = session.user_ID == user_ID

    var parentData: ParentData? = null
    var childData : ChildData? = null


    // this is a Check for wheter or not the user who uses a function 1. has that role to do so 2. wether it has initialized data of that role
    // this avoids crashes or unexpected behavior when calling a function
    fun <T> withParentData(action: ParentData.() -> T): T? {
        if (user_role != UserRole.PARENT) { println("User is not a Parent"); return null}
        if(parentData == null)  { println("User does not have PARENT DATA"); return null}
        return parentData?.action()
    }   
    // this is a Check for wheter or not the user who uses a function 1. has that role to do so 2. wether it has initialized data of that role
    // this avoids crashes or unexpected behavior when calling a function
    fun <T> withChildData(action: ChildData.() -> T): T? {      
        if (user_role != UserRole.CHILD) { println("User is not a Child"); return null}
        if(childData == null)  { println("User does not have CHILD DATA"); return null}
        return childData?.action()
    }


    fun changeUserRole(selected_role : UserRole)       // still needs some tweaks like when selecting one that x happens with other subclass                         
    {                                                     
        user_role = selected_role

        when (selected_role)    // already looking at selected role so no need to selected_role.UserRole.PARENT
        {
            UserRole.PARENT -> {
                if (parentData == null) 
                {
                    parentData = ParentData(
                        user_owner_of_data = this,
                        // Fill in with requests for possible data 
                    )
                    println("You are now a Parent!")
                }
                else {
                    println("You already are a Parent as role.")
                }
                // Delete the users ChildData?
            }
            UserRole.CHILD -> {
                if (childData == null) 
                {
                    childData = ChildData(
                        user_owner_of_data = this
                        // Fill in with request for possible data
                    )
                    println("You are now a care-receiver!")
                }
                else {
                    println("You already are a care-receiver as role.")
                }
                // Delete the Users ParentData?
            }
        }
    }
    
    // simple User user_name change
    fun changeUserName(given_user_name : String) { 
        user_name = given_user_name
        println("Your user name is now $given_user_name")
    }

   // FIX 4: check the current password, store only the new hash, and log out everywhere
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

    fun getUserInfo() : String {
        return "Name: $name, Username: $user_name, Email: $email"
    }

    fun getUserUserName() : String {
        return user_name
    }

    fun getUserID() : Int {
        return user_ID
    }

    // FIX 1 + 2 + 3: no more adding straight into the member list.
    // This sends an INVITE; the person only joins after they accept with their own session.
    // fun inviteMemberToFamilyTree(userID : Int, family_tree : FamilyTree, session : Session) : FamilyActionResult {
    //     if (!isOwnSession(session)) { println("You can only invite people from your own account."); return FamilyActionResult.UNAUTHORIZED }
    //     val invited_person = searchForUserInDatabase(userID)
    //     return family_tree.inviteToFamily(invited_person, FamilyInviteRole.MEMBER, session)
    // }

    //// TO_CHANGE FUNCTIONS FROM PARENTDATA/CHILDDATA

    // FIX 3: accepting is done by the invited person themselves, with their own session
    // fun acceptInviteToFamilyTree(given_familytree : FamilyTree, session : Session) : Boolean {  // Accepting an invite from a Child/Administrator of FamilyTree to join
    //     if (session.user_ID != user_owner_of_data.user_ID) return false
    //     val result = given_familytree.acceptInvite(session)
    //     if (result == FamilyActionResult.SUCCESS) {
    //         family_trees.add(given_familytree)
    //         if (given_familytree.isAdministrator(user_owner_of_data.user_ID)) list_admin_trees.add(given_familytree)
    //         return true
    //     }
    //     return false
    // }

}
