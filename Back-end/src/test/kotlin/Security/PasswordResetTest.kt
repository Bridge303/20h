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
    private val queues = listOf(BackgroundWork.searches, BackgroundWork.emails, BackgroundWork.importantEmails)
    private val normalExecutors = queues.map { it.executor }

    @BeforeTest
    fun catchEmails() {
        queues.forEach { queue -> queue.executor = Executor { it.run() } }      // right away, so the tests don't have to wait
        emailSender = object : EmailSender {
            override fun send(to: String, subject: String, text: String) { mails.add(Mail(to, text)) }
        }
    }

    @AfterTest
    fun stopCatchingEmails() {
        emailSender = normalSender
        queues.forEachIndexed { i, queue -> queue.executor = normalExecutors[i] }
    }

    // Gives grandma a real password. Returns her email.
    private fun prepareGrandma(): String {
        AccountRepository.updatePasswordHash(grandma, PasswordHasher.hash(old_password.toCharArray()))
        return AccountRepository.findById(grandma)!!.email
    }

    private fun codeFromLastMail(): String = Regex("""\w{4}-\w{4}-\w{4}""").find(mails.last().text)!!.value

    private val wrong_code = "0000-0000-0000"       // a real code never has a 0

    // What is saved in the database: the hash, or null when there is no code
    private fun savedHash(): String? = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT code_hash FROM password_resets WHERE account_id = ?").use { stmt ->
            stmt.setLong(1, grandma)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.getString("code_hash") else null }
        }
    }

    private fun canLogin(email: String, password: String) = login(email, password) is UserLoginResult.USER_LOGIN_SUCCES

    @Test
    fun `the code from the email changes the password and logs out everywhere`() {
        val email = prepareGrandma()
        val token = SessionStore.createSession(grandma.toInt())

        requestPasswordReset(" ${email.uppercase()} ")
        assertEquals(email, mails.single().to)
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, codeFromLastMail(), new_password))

        assertNull(SessionStore.findSession(token))
        assertEquals(2, mails.size)             // the code, and "your password was changed"
        assertFalse(canLogin(email, old_password))
        assertTrue(canLogin(email, new_password))
        assertEquals(3, mails.size)             // and "new login", because this login came from an unknown phone
    }

    @Test
    fun `a wrong code changes nothing`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(email, wrong_code, new_password))
        assertTrue(canLogin(email, old_password))
    }

    @Test
    fun `a code works only once`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        val code = codeFromLastMail()
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, code, new_password))
        assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(email, code, "another-password"))
        assertTrue(canLogin(email, new_password))
    }

    @Test
    fun `an expired code does not work`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        val hash = savedHash()!!
        PasswordResetRepository.deleteAll(grandma)
        PasswordResetRepository.save(grandma, hash, now.minusMinutes(1))        // same code, but too late
        assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(email, codeFromLastMail(), new_password))
    }

    @Test
    fun `a code may be typed in small letters and without dashes`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        val typed = codeFromLastMail().lowercase().replace("-", " ")
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, typed, new_password))
    }

    @Test
    fun `a new request does not break the code you are typing`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        val first = codeFromLastMail()
        requestPasswordReset(email)         // someone else asks for a code too
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, first, new_password))
    }

    @Test
    fun `after a reset the other codes stop working too`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        val first = codeFromLastMail()
        requestPasswordReset(email)
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, codeFromLastMail(), new_password))
        assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(email, first, "another-password"))
    }

    // Otherwise a hacker who is logged in could cancel every code she asks for
    @Test
    fun `a normal password change sends a warning and does not cancel the codes of the owner`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        val code = codeFromLastMail()
        val session = SessionStore.findSession(SessionStore.createSession(grandma.toInt()))!!

        assertEquals(PasswordChangeResult.PASSWORD_CHANGED, changePassword(old_password.toCharArray(), "the-hackers-own1".toCharArray(), session))
        assertTrue("just changed" in mails.last().text)
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, code, new_password))
        assertTrue(canLogin(email, new_password))
    }

    @Test
    fun `a password change that comes too late does not undo the reset`() {
        val email = prepareGrandma()
        val seen_by_hacker = AccountRepository.findById(grandma)!!.passwordHash     // he already started changing it
        requestPasswordReset(email)
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, codeFromLastMail(), new_password))

        assertFalse(AccountRepository.replacePasswordHash(grandma, seen_by_hacker, PasswordHasher.hash("the-hackers-own1".toCharArray())))
        assertTrue(canLogin(email, new_password))
    }

    @Test
    fun `someone else can not block the owner with wrong codes`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        repeat(50) { assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(email, wrong_code, new_password)) }
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, codeFromLastMail(), new_password))
    }

    @Test
    fun `someone else can not block the owner by asking for many codes`() {
        val email = prepareGrandma()
        repeat(20) { requestPasswordReset(email) }      // the hacker
        requestPasswordReset(email)                     // grandma herself, refused by the limit
        // Every code goes to HER inbox, so she can use any of them
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, codeFromLastMail(), new_password))
    }

    @Test
    fun `a weak password does not use up the code`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        repeat(6) { assertEquals(PasswordResetResult.WEAK_PASSWORD, resetPassword(email, codeFromLastMail(), "short")) }
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, codeFromLastMail(), new_password))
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
        assertEquals(PasswordResetResult.WRONG_CODE, resetPassword(unknown, "ABCD-EFGH-JKLM", new_password))
    }

    // Issue #62: a known and an unknown email may not differ in time. Here the work is only collected, not done.
    // So if this function did anything for a known email before answering, the test would notice.
    @Test
    fun `asking for a code does the same for a known and an unknown email`() {
        val email = prepareGrandma()
        val waiting = mutableListOf<Runnable>()
        BackgroundWork.searches.executor = Executor { waiting.add(it) }

        requestPasswordReset(email)
        requestPasswordReset("nobody-$grandma@example.com")
        assertEquals(2, waiting.size)
        assertTrue(mails.isEmpty())
        assertNull(savedHash())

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
        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, code, new_password))
        assertTrue(canLogin(email, new_password))
    }

    @Test
    fun `the password changed email is still sent when the normal work is full`() {
        val email = prepareGrandma()
        requestPasswordReset(email)
        val code = codeFromLastMail()
        BackgroundWork.searches.executor = Executor { }      // full: skips everything
        BackgroundWork.emails.executor = Executor { }

        assertIs<PasswordResetResult.PASSWORD_CHANGED>(resetPassword(email, code, new_password))
        assertEquals(2, mails.size)
        assertTrue("just changed" in mails.last().text)
    }

    @Test
    fun `nobody gets more than 5 codes in 15 minutes`() {
        val email = prepareGrandma()
        repeat(8) { requestPasswordReset(email) }
        assertEquals(5, mails.size)
    }

    @Test
    fun `the code is not saved readable`() {
        requestPasswordReset(prepareGrandma())
        val code = codeFromLastMail()
        assertFalse(savedHash()!!.contains(code, ignoreCase = true))
        assertFalse(savedHash()!!.contains(code.replace("-", ""), ignoreCase = true))
    }
}
