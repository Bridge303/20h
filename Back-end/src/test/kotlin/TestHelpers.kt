import Classes.User
import Security.PasswordHasher
import Security.Session
import java.time.Instant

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

// A session for this user, valid for one hour. Made directly, so the account doesn't have to exist
// and no database is needed. SessionStore itself is tested in SessionStoreTest.kt.
fun sessionFor(user: User): Session = Session(user.user_ID, Instant.now().plusSeconds(3600))
