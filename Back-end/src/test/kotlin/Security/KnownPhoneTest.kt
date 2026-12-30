import Classes.PasswordChangeResult
import Classes.PasswordResetResult
import Classes.UserLoginResult
import Database.DatabaseConnection
import Email.EmailSender
import Email.emailSender
import Functions.BackgroundWork
import Functions.changePassword
import Functions.login
import Functions.requestPasswordReset
import Functions.resetPassword
import Repository.AccountRepository
import Security.PasswordHasher
import Security.SessionStore
import java.util.concurrent.Executor
import kotlin.test.*

// A hacker must never be able to block the real owner. These tests NEED the database.
class KnownPhoneTest : LinkTestBase() {

    private val old_password = "old-password"
    private val new_password = "new-password"
    private lateinit var email: String

    private var lastMail = ""
    private val normalSender = emailSender
    private val queues = listOf(BackgroundWork.searches, BackgroundWork.emails, BackgroundWork.importantEmails)
    private val normalExecutors = queues.map { it.executor }

    @BeforeTest
    fun prepareGrandma() {
        queues.forEach { queue -> queue.executor = Executor { it.run() } }
        emailSender = object : EmailSender {
            override fun send(to: String, subject: String, text: String) { lastMail = text }
        }
        AccountRepository.updatePasswordHash(grandma, PasswordHasher.hash(old_password.toCharArray()))
        email = AccountRepository.findById(grandma)!!.email
    }

    @AfterTest
    fun backToNormal() {
        emailSender = normalSender
        queues.forEachIndexed { i, queue -> queue.executor = normalExecutors[i] }
    }

    private fun success(result: UserLoginResult) = assertIs<UserLoginResult.USER_LOGIN_SUCCES>(result)
    private fun codeFromMail() = Regex("""\w{4}-\w{4}-\w{4}""").find(lastMail)!!.value

    // Strangers use up all their tries for grandma's email
    private fun strangersAttack() {
        repeat(10) { login(email, "a-wrong-guess") }
        assertEquals(UserLoginResult.TOO_MANY_TRIES, login(email, "a-wrong-guess"))
    }

    @Test
    fun `strangers can not block a known phone`() {
        val phone = success(login(email, old_password)).phoneToken
        strangersAttack()
        assertEquals(phone, success(login(email, old_password, phone)).phoneToken)     // and it keeps the same token
    }

    @Test
    fun `a known phone still needs the right password and has 5 tries`() {
        val phone = success(login(email, old_password)).phoneToken
        repeat(5) { assertEquals(UserLoginResult.INVALID_CREDENTIALS, login(email, "a-wrong-guess", phone)) }
        assertEquals(UserLoginResult.TOO_MANY_TRIES, login(email, old_password, phone))
    }

    @Test
    fun `a made-up phone or a phone of someone else is a stranger`() {
        AccountRepository.updatePasswordHash(ben, PasswordHasher.hash(old_password.toCharArray()))
        val bensPhone = success(login(AccountRepository.findById(ben)!!.email, old_password)).phoneToken
        strangersAttack()
        assertEquals(UserLoginResult.TOO_MANY_TRIES, login(email, old_password, "made-up"))
        assertEquals(UserLoginResult.TOO_MANY_TRIES, login(email, old_password, bensPhone))
    }

    // The whole story: a hacker is logged in, and does everything he can to keep grandma out
    @Test
    fun `grandma can always take her account back`() {
        val hacker = success(login(email, old_password))

        requestPasswordReset(email)
        val code = codeFromMail()
        repeat(20) { requestPasswordReset(email) }                              // he floods her inbox
        repeat(50) { resetPassword(email, "0000-0000-0000", new_password) }     // he uses wrong codes
        strangersAttack()                                                       // he blocks the login

        val herPhone = assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, code, new_password)).phoneToken
        repeat(10) { login(email, old_password, hacker.phoneToken) }            // and he blocks it again, before she logs in

        success(login(email, new_password, herPhone))                           // she is in
        assertNull(SessionStore.findSession(hacker.token))                      // he is out
        assertEquals(UserLoginResult.TOO_MANY_TRIES, login(email, old_password, hacker.phoneToken))     // his phone is a stranger now
    }

    @Test
    fun `a password change keeps your own phone and forgets the others`() {
        val hersLogin = success(login(email, old_password))
        val hackersPhone = success(login(email, old_password)).phoneToken
        val session = SessionStore.findSession(hersLogin.token)!!

        assertEquals(PasswordChangeResult.PASSWORD_CHANGED,
            changePassword(old_password.toCharArray(), new_password.toCharArray(), session, hersLogin.phoneToken))
        strangersAttack()

        success(login(email, new_password, hersLogin.phoneToken))
        assertEquals(UserLoginResult.TOO_MANY_TRIES, login(email, new_password, hackersPhone))
    }

    @Test
    fun `the phone token is not saved readable and does not log you in`() {
        val phone = success(login(email, old_password)).phoneToken
        assertNull(SessionStore.findSession(phone))
        val saved = DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("SELECT token_hash FROM known_phones WHERE account_id = ?").use { stmt ->
                stmt.setLong(1, grandma)
                stmt.executeQuery().use { rs -> rs.next(); rs.getString("token_hash") }
            }
        }
        assertNotEquals(phone, saved)
    }

    @Test
    fun `an unknown email gets the same answers`() {
        val unknown = "nobody-$grandma@example.com"
        repeat(5) { assertEquals(UserLoginResult.INVALID_CREDENTIALS, login(unknown, old_password, "made-up")) }
        assertEquals(UserLoginResult.TOO_MANY_TRIES, login(unknown, old_password))
    }
}
