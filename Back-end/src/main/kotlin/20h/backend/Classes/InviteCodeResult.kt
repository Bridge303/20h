package Classes

enum class InviteCodeResult(val message: String, val httpStatus: Int) {
    REQUEST_SENT("Request sent, the other person still has to accept it", 200),
    WRONG_CODE("This code is wrong or has expired", 400),
    OWN_CODE("You can't use your own code", 400),
    ALREADY_LINKED("You already have a link or an open request with this person", 409),
    TOO_MANY_TRIES("Too many tries, please wait 15 minutes", 429)
}