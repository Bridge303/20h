import Classes.PasswordResetResult
import Classes.UserLoginResult
import Classes.UserSignUpResult
import Database.DatabaseConnection
import Email.EmailSender
import Email.emailSender
import Functions.*
import Repository.AccountRepository
import Security.PasswordHasher
import Security.SessionStore
import java.util.Collections
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.*

// Each test describes the SAFE behaviour, so it is red until the problem is fixed. They NEED the database.
class ResetBypassTest : LinkTestBase() {
    private class Mail(val to: String, val subject: String, val text: String)

    private val oldPassword = "old-password"
    private val newPassword = "new-password"
    private val mails = Collections.synchronizedList(mutableListOf<Mail>())
    private val normalSender = emailSender
    private val queues = listOf(BackgroundWork.searches, BackgroundWork.emails, BackgroundWork.importantEmails)
    private val normalExecutors = queues.map { it.executor }
    private lateinit var email: String

    @BeforeTest
    fun prepare() {
        queues.forEach { queue -> queue.executor = Executor { it.run() } }
        emailSender = object : EmailSender {
            override fun send(to: String, subject: String, text: String) { mails.add(Mail(to, subject, text)) }
        }
        AccountRepository.updatePasswordHash(grandma, PasswordHasher.hash(oldPassword.toCharArray()))
        email = AccountRepository.findById(grandma)!!.email
    }

    @AfterTest
    fun restore() {
        emailSender = normalSender
        queues.forEachIndexed { i, queue -> queue.executor = normalExecutors[i] }
    }

    // MySQL finds the same account for this spelling
    private fun accented() = email.replaceFirst("a", "á")
    private fun mailsToGrandma() = mails.count { it.to == email }

    @Test
    fun `an accent in the email gives no extra login tries`() {
        repeat(5) { login(email, "a-wrong-guess") }
        assertEquals(UserLoginResult.TOO_MANY_TRIES, login(email, oldPassword))
        assertFalse(login(accented(), oldPassword) is UserLoginResult.USER_LOGIN_SUCCES)
    }

    @Test
    fun `an accent in the email gives no extra reset emails`() {
        repeat(5) { requestPasswordReset(email) }
        repeat(5) { requestPasswordReset(accented()) }
        assertEquals(5, mailsToGrandma())
    }

    @Test
    fun `failed logins can not block someone's reset emails`() {
        repeat(6) { login("reset-request:$email", "a-wrong-guess") }
        requestPasswordReset(email)
        assertEquals(1, mailsToGrandma())
    }

    @Test
    fun `failed logins can not switch off the new phone warning`() {
        repeat(6) { login("new-phone-email:$grandma", "a-wrong-guess") }
        assertIs<UserLoginResult.USER_LOGIN_SUCCES>(login(email, oldPassword))
        assertEquals(1, mailsToGrandma())
    }

    @Test
    fun `logging in to another account does not reset someone's reset email limit`() {
        val attacker = "reset-request:$email"
        val password = "Zebra-Kettle-Moon9"
        try {
            // If signUp refuses this address, that is a fine fix too
            val made = signUp("Attacker", attacker, "+32470123456", password) == UserSignUpResult.USER_SIGNUP_SUCCES
            repeat(3) {
                repeat(4) { requestPasswordReset(email) }
                if (made) login(attacker, password)
            }
            assertTrue(mailsToGrandma() <= 5, "grandma got ${mailsToGrandma()} emails")
        } finally {
            DatabaseConnection.withConnection { c ->
                c.prepareStatement("DELETE FROM accounts WHERE email = ?").use { it.setString(1, attacker); it.executeUpdate() }
            }
        }
    }

    @Test
    fun `a login with the old password during a reset gets no working session`() {
        requestPasswordReset(email)
        val code = Regex("""\w{4}-\w{4}-\w{4}""").find(mails.last().text)!!.value
        val stop = AtomicBoolean(false)
        val tokens = Collections.synchronizedList(mutableListOf<String>())
        val attackers = List(3) {
            thread {
                while (!stop.get()) {
                    val result = login(email, oldPassword)
                    if (result is UserLoginResult.USER_LOGIN_SUCCES) tokens.add(result.token)
                }
            }
        }
        Thread.sleep(500)
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, code, newPassword))
        Thread.sleep(1500)
        stop.set(true)
        attackers.forEach { it.join() }
        assertTrue(tokens.isNotEmpty())
        assertEquals(0, tokens.count { SessionStore.findSession(it) != null })
    }
}
