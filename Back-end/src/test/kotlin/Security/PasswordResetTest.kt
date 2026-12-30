import Classes.PasswordResetResult
import Classes.UserLoginResult
import Database.DatabaseConnection
import Email.EmailSender
import Email.emailSender
import Functions.BackgroundWork
import Functions.login
import Functions.requestPasswordReset
import Functions.resetPassword
import Repository.AccountRepository
import Repository.PasswordResetRepository
import Security.PasswordHasher
import Security.SessionStore
import java.util.concurrent.Executor
import kotlin.test.*

// Tests for "forgot password". They NEED the database, just like the link tests.
class PasswordResetTest : LinkTestBase() {

    private val old_password = "old-password"
    private val new_password = "new-password"

    // Catches the emails, so the tests can read the code
    private class Mail(val to: String, val text: String)
    private val mails = mutableListOf<Mail>()
    private val normalSender = emailSender
    private val normalExecutor = BackgroundWork.executor

    @BeforeTest
    fun catchEmails() {
        BackgroundWork.executor = Executor { it.run() }     // right away, so the tests don't have to wait
        emailSender = object : EmailSender {
            override fun send(to: String, subject: String, text: String) { mails.add(Mail(to, text)) }
        }
    }

    @AfterTest
    fun stopCatchingEmails() {
        emailSender = normalSender
        BackgroundWork.executor = normalExecutor
    }

    // Gives grandma a real password. Returns her email.
    private fun prepareGrandma(): String {
        AccountRepository.updatePasswordHash(grandma, PasswordHasher.hash(old_password.toCharArray()))
        return AccountRepository.findById(grandma)!!.email
    }

    private fun codeFromLastMail(): String = Regex("""\d{4} \d{4}""").find(mails.last().text)!!.value

    private fun wrongCode(): String = if (codeFromLastMail() == "0000 0000") "1111 1111" else "0000 0000"

    private fun canLogin(email: String, password: String) = login(email, password) is UserLoginResult.USER_LOGIN_SUCCES

    @Test
    fun `the code from the email changes the password and logs out everywhere`() {
        val email = prepareGrandma()
        val token = SessionStore.createSession(grandma.toInt())

        requestPasswordReset(" ${email.uppercase()} ")
        assertEquals(email, mails.single().to)
        assertEquals(PasswordResetResult.PASSWORD_CHANGED, resetPassword(email, codeFromLastMail(), new_password))

        assertNull(SessionStore.findSession(token))
        assertFalse(canLogin(email, old_password))
        assertTrue(canLogin(email, new_password))
        assertEquals(2, mails.size)             // the code, and "your password was changed"
    }

    @Test
    fun `a wrong code changes nothing`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(email, wrongCode(), new_password))
        assertTrue(canLogin(email, old_password))
    }

    @Test
    fun `a code works only once`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        val code = codeFromLastMail()
        assertEquals(PasswordResetResult.PASSWORD_CHANGED, resetPassword(email, code, new_password))
        assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(email, code, "another-password"))
        assertTrue(canLogin(email, new_password))
    }

    @Test
    fun `an expired code does not work`() {
        val email = prepareGrandma()
        PasswordResetRepository.save(grandma, PasswordHasher.hash("12345678".toCharArray()), now.minusMinutes(1))
        assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(email, "12345678", new_password))
    }

    @Test
    fun `a new code replaces the old one`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        val first = codeFromLastMail()
        requestPasswordReset(email)
        assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(email, first, new_password))
        assertEquals(PasswordResetResult.PASSWORD_CHANGED, resetPassword(email, codeFromLastMail(), new_password))
    }

    @Test
    fun `after 5 wrong tries the right code is refused, also a new one`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        repeat(5) { assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(email, wrongCode(), new_password)) }
        assertEquals(PasswordResetResult.TOO_MANY_TRIES, resetPassword(email, codeFromLastMail(), new_password))

        requestPasswordReset(email)
        assertEquals(PasswordResetResult.TOO_MANY_TRIES, resetPassword(email, codeFromLastMail(), new_password))
        assertTrue(canLogin(email, old_password))
    }

    @Test
    fun `a weak password does not use up the code`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        repeat(6) { assertEquals(PasswordResetResult.WEAK_PASSWORD, resetPassword(email, codeFromLastMail(), "short")) }
        assertEquals(PasswordResetResult.PASSWORD_CHANGED, resetPassword(email, codeFromLastMail(), new_password))
    }

    @Test
    fun `a code of someone else does not work`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        requestPasswordReset(AccountRepository.findById(ben)!!.email)
        assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(email, codeFromLastMail(), new_password))
    }

    @Test
    fun `an unknown email gets no email and the same answer as a wrong code`() {
        val unknown = "nobody-$grandma@example.com"
        requestPasswordReset(unknown)
        assertTrue(mails.isEmpty())
        assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(unknown, "12345678", new_password))
    }

    // Issue #62: a known and an unknown email may not differ in time. Here the work is only collected, not done.
    // So if this function did anything for a known email before answering, the test would notice.
    @Test
    fun `asking for a code does the same for a known and an unknown email`() {
        val email = prepareGrandma()
        val waiting = mutableListOf<Runnable>()
        BackgroundWork.executor = Executor { waiting.add(it) }

        requestPasswordReset(email)
        requestPasswordReset("nobody-$grandma@example.com")
        assertEquals(2, waiting.size)
        assertTrue(mails.isEmpty())
        assertNull(PasswordResetRepository.findCodeHash(grandma, now))

        waiting.forEach { it.run() }
        assertEquals(email, mails.single().to)
    }

    @Test
    fun `a broken email service does not stop the password change`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        val code = codeFromLastMail()
        emailSender = object : EmailSender {
            override fun send(to: String, subject: String, text: String) = throw IllegalStateException("email service is down")
        }
        assertEquals(PasswordResetResult.PASSWORD_CHANGED, resetPassword(email, code, new_password))
        assertTrue(canLogin(email, new_password))
    }

    @Test
    fun `nobody gets more than 5 codes in 15 minutes`() {
        val email = prepareGrandma()
        repeat(8) { requestPasswordReset(email) }
        assertEquals(5, mails.size)
    }

    @Test
    fun `the code is not saved readable`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        val saved = DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("SELECT code_hash FROM password_resets WHERE account_id = ?").use { stmt ->
                stmt.setLong(1, grandma)
                stmt.executeQuery().use { rs -> rs.next(); rs.getString("code_hash") }
            }
        }
        assertFalse(saved.contains(codeFromLastMail().replace(" ", "")))
        assertTrue(PasswordHasher.verify(codeFromLastMail().replace(" ", "").toCharArray(), saved))
    }
}
