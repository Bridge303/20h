package Functions
import Classes.*
import Security.PasswordHasher
import Security.SessionStore
import Repository.AccountRepository
import Repository.LinkRepository
import Repository.LocationRepository
import Repository.LocationRow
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

// Latest location of someone, only if the viewer is allowed to see it
fun checkLatestLocation(viewerId: Long, supervisedId: Long): LocationRow? {
    if (!LinkRepository.canSeeLocation(viewerId, supervisedId)) return null
    return LocationRepository.findByAccountId(supervisedId)
}

// change the timer for when the sever should ping 
fun changeTimeAlert() {
    // pass
}

// Checks if the user is in the given tree so it doesn't accidently change stuff when not in tree (safety check aswel)
fun checkIfUserIsInTree(user : User, family_tree : FamilyTree) : Boolean {
    return family_tree.isInTree(user.user_ID)
}


// Search for a user in database with given info and return the Object User itself
fun searchForUserInDatabase(userID : Int) : User? {
    val account = AccountRepository.findById(userID.toLong()) ?: return null
    return User(
        name = account.name,
        user_name = account.name,     // the database has no username column yet
        password_hash = account.passwordHash,
        email = account.email,
        phone_number = account.phone,
        user_ID = account.id.toInt()
    )
}

// makes a tree       // Make sure that it doesn't need more information than possibly given upon creation Init function
fun MakeTreeInitialization(user_making_the_tree : User) : FamilyTree{
    var thisUsersFamilyTree = FamilyTree(
        family_first_child = user_making_the_tree,
        family_tree_administrator_par = mutableListOf(),
        family_tree_name = "noname" // should be a request for a name 
    )
    return thisUsersFamilyTree
}
// server sided Alert to ping the family members
// Different type of alerts :

fun checkActivity(accountId: Long, thresholdHours: Int): ActivityStatus  {
    val latest = LocationRepository.findByAccountId(accountId)
    if (latest == null) {
        return ActivityStatus.NEVER_SENT
    }

    val limit = LocalDateTime.now(ZoneOffset.UTC).minusHours(thresholdHours.toLong())
    if (latest.recordedAt < limit) {
        return ActivityStatus.INACTIVE
    }

    return ActivityStatus.FINE
}

// Alerts every supervisor whose own time limit has passed. Returns who got an alert.
fun alertWhenNoActivityDetected(accountId: Long): List<Long> {
    val alerted = mutableListOf<Long>()
    for (link in LinkRepository.findSupervisorsOf(accountId)) {  // one round per accepted supervisor (checks every row in the database)
        if (!link.getsAlerts) continue        // skips supervisors who turned alerts off.
        val status = checkActivity(accountId, link.inactivityThreshold)
        if (status == ActivityStatus.INACTIVE) {
            println("ALERT to ${link.supervisorId}: no activity for account $accountId")
            alerted.add(link.supervisorId)
        }
    }
    return alerted
}

// When there is simply no connection with the phone (It gives back no connection like : dead battery, broken phone, no internet....)
fun alertWhenNoConnectionEstablishedWithUser(){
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
//         println("You are still attempting to connect with the servers of the App")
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
