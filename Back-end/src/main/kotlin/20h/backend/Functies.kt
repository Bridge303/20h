package Functions

import Classes.*
import Security.PasswordHasher
import Security.SessionStore
import Security.Session
import Repository.AccountRepository
import Repository.LinkRepository
import Repository.LinkRow
import Repository.LocationRepository
import Repository.LocationRow
import Security.isStrongPassword
import java.time.LocalDateTime
import java.time.ZoneOffset

//         Server sided functions           //

enum class ActivityStatus { //for line 96
    NEVER_SENT,
    INACTIVE,
    FINE
}

//OLD SYSTEM FUNCTIONS

// Get a new location for user given
fun getNewLocation(user : User) : Location {
    var locationExmple =  Location(
        1.21,
        1.21,
        1.23
    )
    return locationExmple
}

// change the timer for when the sever should ping 
fun changeTimeAlert() { //I think that check activity already does this.
    // pass
}

// Checks if the user is in the given tree so it doesn't accidently change stuff when not in tree (safety check aswel)
fun checkIfUserIsInTree(user : User, family_tree : FamilyTree) : Boolean {
    return family_tree.isInTree(user.user_ID)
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

// NEW SYSTEM FUNCTIONS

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


//               ALERTS:             //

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


//         LOCATION         //

// Latest location of someone, only if the viewer is allowed to see it
fun checkLatestLocation(viewerId: Long, supervisedId: Long): LocationRow? {
    if (!LinkRepository.canSeeLocation(viewerId, supervisedId)) return null
    return LocationRepository.findByAccountId(supervisedId)
}

// Latest location of someone the logged-in user supervises, or null if that's not allowed.
fun latestLocationOf(supervisedId: Long, session: Session): LocationRow? {
    val me = session.user_ID.toLong()
    return checkLatestLocation(me, supervisedId)
}


//          LINKS:              //

// TODO 1: call LinkRepository.request
fun requestLink(supervisorId: Long, supervisedId: Long, session: Session) {
    val me = session.user_ID.toLong()
    LinkRepository.request(supervisorId, supervisedId, me)
}

// TODO 2: get "me", then call LinkRepository.accept
fun acceptLink(supervisorId: Long, supervisedId: Long, session: Session): Boolean {
    val me = session.user_ID.toLong()
    return LinkRepository.accept(supervisorId, supervisedId, me)
}

//remove link
fun removeLink(supervisorId: Long, supervisedId: Long, session: Session): Boolean {
    val me = session.user_ID.toLong()
    return LinkRepository.remove(supervisorId, supervisedId, me)
}

// Called by the supervised person (grandma)
fun setMyLocationSharing(supervisorId: Long, enabled: Boolean, session: Session): Boolean {
    val me = session.user_ID.toLong()
    return LinkRepository.setLocationSharing(
        supervisorId = supervisorId,
        supervisedId = me,
        changedBy = me,
        enabled = enabled,
    )
}

// Called by the supervisor (Ben)
fun setMyInactivityThreshold(supervisedId: Long, hours: Int, session: Session): Boolean {
    val me = session.user_ID.toLong()
    return LinkRepository.setInactivityThreshold(
        supervisorId = me,
        supervisedId = supervisedId,
        changedBy = me,
        hours = hours,
    )
}

// Link requests sent to the logged-in user that still needs an answer.
fun myPendingRequests(session: Session): List<LinkRow> {
    val me = session.user_ID.toLong()
    return LinkRepository.findPendingFor(me)
}

//IDEA
//registerNewDevice(account, newPublicKey, proof):
//if account has no devices yet:
//// what do you require here?
//else:
//// who or what must vouch for this key?
//save key as PENDING or TRUSTED?
//notify ???


//          accounts:               //

fun changePassword(currentPassword: CharArray, newPassword: CharArray, session: Session): Boolean {
    val me = session.user_ID.toLong()
    val account = AccountRepository.findById(me) ?: return false

    if (!PasswordHasher.verify(currentPassword, account.passwordHash)) {
        return false
    }

    if (!isStrongPassword(newPassword)) return false

    val newHash = PasswordHasher.hash(newPassword)
    if (!AccountRepository.updatePasswordHash(me, newHash)) return false

    SessionStore.endAllSessionsForUser(session.user_ID)
    return true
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
