import Classes.User
import Security.PasswordHasher
import Security.Session
import Security.SessionStore

// Small helpers shared by ALL test files. None of them need a database.

// A quick test user. Without a password it gets a fake hash, because real hashing is slow on purpose.
fun makeUser(id: Int, password: String? = null) = User(
    name = "User$id",
    user_name = "user$id",
    password_hash = if (password == null) "no-real-hash" else PasswordHasher.hash(password.toCharArray()),
    email = "user$id@example.com",
    phone_number = "+3240000000$id",
    user_ID = id
)

// Logs this user in, the same way login() does after a correct password
fun sessionFor(user: User): Session =
    SessionStore.findSession(SessionStore.createSession(user.user_ID))!!
