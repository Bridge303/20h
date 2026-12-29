package Security


private const val MIN_LENGTH = 12
private const val MAX_LENGTH = 128
private const val MIN_DIFFERENT_CHARS = 5

private val COMMON_WORDS = setOf(
    // English
    "password", "passwort", "welcome", "login", "admin", "administrator", "secret",
    "letmein", "changeme", "iloveyou", "sunshine", "princess", "dragon", "monkey",
    "football", "baseball", "superman", "batman", "master", "shadow", "summer", "default" , "test", "tiger", "hockey" , "arsenal" , "barca" ,
    // Keyboard
    "qwerty", "qwertyuiop", "azerty", "azertyuiop", "asdfghjkl", "abc", "abcdef",
    // Dutch
    "wachtwoord", "welkom", "geheim", "hallo", "voetbal", "zomer", "liefde",
    "schatje", "belgie", "vlaanderen", "brussel", "antwerpen",
    // Family
    "grandma", "grandpa", "oma", "opa", "mama", "papa", "familie", "family"
)

// Passwords that are long enough, but still easy to guess
private val COMMON_PASSWORDS: Set<String> by lazy {
    object {}.javaClass.getResourceAsStream("/common-passwords.txt")!!
        .bufferedReader()
        .useLines { lines ->
            lines.map { it.trim().lowercase() }
                .filter { it.length >= MIN_LENGTH }
                .toSet()
        }
}

fun isStrongPassword(password: CharArray, email: String): Boolean {
    if (password.size < MIN_LENGTH) return false
    if (password.size > MAX_LENGTH) return false

    val text = password.concatToString().lowercase()
    if (text.toSet().size < MIN_DIFFERENT_CHARS) return false
    if (text in COMMON_PASSWORDS) return false

    val name = email.substringBefore('@').lowercase()
    if (name.length >= 4 && name in text) return false
    if (text == email.lowercase()) return false

    val base = text.trim { !it.isLetter() } //cuts the word so that there are only letters
    if (base in COMMON_WORDS) return false

    //prevents password1password1
    for (size in 1..text.length / 2) { // elke char tot de helft van de lengte
        val piece = text.take(size) //only takes the first part of the password
        val times = text.length / piece.length
        if (piece.repeat(times) == text) return false
    }


    return true
}