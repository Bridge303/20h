package Functions
import Classes.*
import Security.PasswordHasher
import Security.Session
import Security.SessionStore
import Repository.AccountRepository
import Repository.LocationRepository
import java.time.LocalDateTime
import java.time.ZoneOffset

//         Server sided functions           //

enum class ActivityStatus { //for line 96
    NEVER_SENT,
    INACTIVE,
    FINE
}

// Get a new location for user given
fun getNewLocation(user : User) : Location {
    var locationExmple =  Location(
        1.21,
        1.21,
        1.23
    )
    return locationExmple
}

// Check latest given location by server
fun checkLatestLocation(user : User) : Location{
    // pass
    var locationExmple = Location(
        1.21,
        1.21,
        1.23
    )
    return locationExmple
}

// change the timer for when the sever should ping 
fun changeTimeAlert() {
    // pass
}

//  Check if is adminstrator so not everybody can just change settings
fun checkIfUserIsAdminstratorOfTree(user : User, family_tree : FamilyTree) : Boolean{
    return family_tree.isAdministrator(user.user_ID)
}

// Check if user is the "Child" Owner of a Tree 
fun checkIfUserIsChildOwnerOfTree(user : User, family_tree : FamilyTree) : Boolean{
    return family_tree.isOwner(user.user_ID)
}

    // Gives numbers from 1-X back and can see if User is (0)undefined, just (1)User, (2)Parent or (3) Child respectively
fun checkUserSubClass(user : User) : UserRole{
    var temp_user_UserRole = user.user_role
    return temp_user_UserRole
}

// Checks if the user is in the given tree so it doesnt accidently change stuff when not in tree (safety check aswel)
fun checkIfUserIsInTree(user : User, family_tree : FamilyTree) : Boolean {
    return family_tree.isInTree(user.user_ID)
}

// Search for a user in database with given info and return the Object User itself
// Search for a user in database with given info and return the Object User itself
fun searchForUserInDatabase(userID : Int) : User{
    //Simpel voor kleine tests te runnen
    // TODO: load from the `accounts` table with a PreparedStatement (never build SQL with string concatenation)
    val user1 = User(
        "Name1",
        "username1",
        PasswordHasher.hash("124azeza".toCharArray()),   // test data: store only the hash
        "emailofUserOne",
        "+32412521523",
        userID,
        UserRole.CHILD
    )
    return user1
}
// makes a tree for the Child       // Make sure that it doesnt need more information then possibly given upon creation for User.CHILD Init function
fun childMakeTreeInitialization(user_making_the_tree : User) : FamilyTree{
    var thisUsersFamilyTree = FamilyTree(
        family_first_child = user_making_the_tree,
        family_extra_childs_par = mutableListOf(),
        family_tree_administrator_par = mutableListOf(),
        family_tree_members_par = mutableListOf(),
        family_tree_name = "noname" // should be a request for a name 
    )
    return thisUsersFamilyTree
}
// server sided Alert to ping the family members
// Different type of alerts :

fun checkActivity(accountId: Long): ActivityStatus {
    val latest = LocationRepository.findByAccountId(accountId)
    if (latest == null) {
        return ActivityStatus.NEVER_SENT
    }

    val limit = LocalDateTime.now(ZoneOffset.UTC).minusHours(20)
    if (latest.recordedAt < limit) {
        return ActivityStatus.INACTIVE
    }

    return ActivityStatus.FINE
}

// When there is no movement or recent activity on the phone or other (devices???)
fun alertWhenNoActivityDetected(accountId: Long) {
    val status = checkActivity(accountId)
    if (status == ActivityStatus.INACTIVE) {
        println("ALERT: no activity for account $accountId ")
    }
}

// When there is simply no connection with the phone (It gives back no connection like : dead battery, broken phone, no internet....)
fun alertWhenNoConnectionEstablishedWithElder(){
    //pass
}



//          No account yet or needed :          //

// Login to already made account
//   1. find the account by email in the database
//   2. PasswordHasher.verify(given_password, account.password_hash)
//   3. if correct: return SessionStore.createSession(account.user_ID)  -> the app keeps this token
//   4. if wrong: return the SAME error for "unknown email" and "wrong password" (don't reveal which emails exist)

fun login(user_given_email : String, user_given_password : String) : UserLoginResult {
    val account = AccountRepository.findByEmail(user_given_email) ?: return UserLoginResult.INVALID_CREDENTIALS  // no email found
    if (!PasswordHasher.verify(user_given_password.toCharArray(), account.passwordHash)) { return UserLoginResult.INVALID_CREDENTIALS }           // wrong password}
    val token = SessionStore.createSession(account.id.toInt())
    return UserLoginResult.USER_LOGIN_SUCCES(token)   // GIVE TOKEN WITH SUCCES
}

// Make account 
fun signUp() {
    // pass
}




//      Database <=> App Requests


// fun serverConnectionStatus() : ConnectionStatus{
//     if (ConnectionStatus == PENDING) {
//         println("You are still attempting connecting with the servers of the App")
//         return PENDING
//     }
//     if (ConnectionStatus == CONNECTED) {
//         println("You are Connected with the servers of the App")
//         return CONNECTED
//     }
//     if (ConnectionStatus == DISCONNECTED) {
//         println("You are Disconnected with the servers of the App")
//         return DISCONNECTED
//     }
//     return UNKNOWN
// }
