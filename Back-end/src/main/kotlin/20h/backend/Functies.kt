package Functions

import Security.KnownPhones
import Security.LoginLimiter
import Classes.*
import Security.PasswordHasher
import Security.hashToken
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
        val needsAlert = when (checkActivity(accountId, link.inactivityThreshold)) {
            ActivityStatus.FINE -> false
            ActivityStatus.INACTIVE -> true
            ActivityStatus.NEVER_SENT -> isWaitingTooLong(link)
        }
        if (needsAlert) {
            println("ALERT to ${link.supervisorId}: no activity for account $accountId")
            alerted.add(link.supervisorId)
        }
    }
    return alerted
}

// No location at all: the time counts from the moment the link was accepted,
// so a new link doesn't give an alert right away.
private fun isWaitingTooLong(link: LinkRow): Boolean {
    val acceptedAt = link.acceptedAt ?: return false
    val limit = LocalDateTime.now(ZoneOffset.UTC).minusHours(link.inactivityThreshold.toLong())
    return acceptedAt < limit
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

fun saveMyLocation (latitude: Double, longitude: Double, errorRadius: Int?, session: Session): Boolean {
    if (latitude < -90  || latitude > 90) {return false}
    if (longitude < -180 || longitude > 180) {return false}
    if (errorRadius !in 0..65535 && errorRadius != null) {return false}

    val me = session.user_ID.toLong()
    LocationRepository.create(me, latitude, longitude, errorRadius, recordedAt = LocalDateTime.now(ZoneOffset.UTC))
    return true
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
//notify ?


//          accounts:               //

// Someone with your unlocked phone can't keep guessing: 5 tries every 15 minutes, just like login.
// phoneToken: the one this phone got when it logged in, so it stays a known phone
fun changePassword(currentPassword: CharArray, newPassword: CharArray, session: Session, phoneToken: String? = null): PasswordChangeResult {
    val me = session.user_ID.toLong()
    val limiterKey = "change-password:$me"      // its own count, so this never blocks the normal login
    if (!LoginLimiter.allowTry(limiterKey)) return PasswordChangeResult.TOO_MANY_TRIES

    val account = AccountRepository.findById(me) ?: return PasswordChangeResult.ACCOUNT_NOT_FOUND
    if (!PasswordHasher.verify(currentPassword, account.passwordHash)) return PasswordChangeResult.WRONG_PASSWORD
    LoginLimiter.reset(limiterKey)              // the right person, so a weak new password doesn't count as a try

    if (!isStrongPassword(newPassword, account.email)) return PasswordChangeResult.WEAK_PASSWORD

    val newHash = PasswordHasher.hash(newPassword)
    // Only if nobody changed the password in the meantime, so this can't undo a "forgot password" of the owner
    if (!AccountRepository.replacePasswordHash(me, account.passwordHash, newHash)) return PasswordChangeResult.WRONG_PASSWORD

    lockOutEveryoneElse(me, keepPhone = phoneToken)
    sendPasswordChangedEmail(account.email)
    return PasswordChangeResult.PASSWORD_CHANGED
}

//          No account yet or needed :          //

// Login to already made account
//   1. find the account by email in the database
//   2. PasswordHasher.verify(given_password, account.password_hash)
//   3. if correct: return SessionStore.createSession(account.user_ID)  -> the app keeps this token
//   4. if wrong: return the SAME error for "unknown email" and "wrong password" (don't reveal which emails exist)


// Only used to make an unknown email take as long as a wrong password
private val FAKE_HASH = PasswordHasher.hash("not-a-real-password".toCharArray())

// phoneToken: the one this phone got at an earlier login or password reset. The app sends it if it has one.
fun login(user_given_email : String, user_given_password : String, phoneToken : String? = null) : UserLoginResult {
    val email = cleanEmail(user_given_email)
    val account = AccountRepository.findByEmail(email)

    // A known phone has its own tries. All strangers together share the tries of this email.
    val isKnownPhone = phoneToken != null && KnownPhones.isKnown(account?.id ?: 0, phoneToken)
    val limiterKey = if (isKnownPhone) "known-phone:${hashToken(phoneToken!!)}" else email
    if (!LoginLimiter.allowTry(limiterKey)) return UserLoginResult.TOO_MANY_TRIES

    if (account == null) { //issue #62
        PasswordHasher.verify(user_given_password.toCharArray(), FAKE_HASH) // only to take as long as a wrong password.
        return UserLoginResult.INVALID_CREDENTIALS
    }
    if (!PasswordHasher.verify(user_given_password.toCharArray(), account.passwordHash)) { return UserLoginResult.INVALID_CREDENTIALS }

    LoginLimiter.reset(limiterKey)
    val token = SessionStore.createSession(account.id.toInt())
    val newPhoneToken = if (isKnownPhone) phoneToken!! else KnownPhones.remember(account.id)

    // Was the password changed while we were checking the old one? Then this login doesn't count.
    // Otherwise a hacker with the old password could slip in at the exact moment the owner resets it.
    if (AccountRepository.findById(account.id)?.passwordHash != account.passwordHash) {
        SessionStore.endSession(token)
        KnownPhones.forget(account.id, newPhoneToken)
        return UserLoginResult.INVALID_CREDENTIALS
    }
    if (!isKnownPhone) sendNewPhoneEmail(account.id, account.email)
    return UserLoginResult.USER_LOGIN_SUCCES(token, newPhoneToken)
}
