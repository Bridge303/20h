import Classes.UserLoginResult
import Classes.UserSignUpResult
import Database.DatabaseConnection
import Functions.*
import Repository.AccountRepository
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.util.UUID
import kotlin.test.*

private const val GOOD_PASSWORD = "paarse-fiets-regen-42"

// Wrong input is refused before the database is used, so these work without MySQL
class SignUpCheckTest {

    private fun trySignUp(
        name: String = "Ben",
        email: String = "ben@example.com",
        phone: String = "+32470123456",
        password: String = GOOD_PASSWORD
    ) = signUp(name, email, phone, password)

    @Test
    fun `wrong names are refused`() {
        for (name in listOf("", "   ", "a".repeat(101))) {
            assertEquals(UserSignUpResult.INVALID_NAME, trySignUp(name = name))
        }
    }

    @Test
    fun `wrong emails are refused`() {
        for (email in listOf("", "ben", "ben@", "@example.com", "ben@example", "ben @example.com", "a@b@c.com")) {
            assertEquals(UserSignUpResult.INVALID_EMAIL, trySignUp(email = email), email)
        }
    }

    @Test
    fun `wrong phone numbers are refused`() {
        for (phone in listOf("", "123", "hello12345", "+3247012345678901")) {
            assertEquals(UserSignUpResult.INVALID_PHONE, trySignUp(phone = phone), phone)
        }
    }

    @Test
    fun `weak passwords are refused`() {
        for (password in listOf("", "short", "aaaaaaaaaaaaaaa", "Password1234", "ben@example.com", "x1y2z3".repeat(30))) {
            assertEquals(UserSignUpResult.WEAK_PASSWORD, trySignUp(password = password), password)
        }
    }

    @Test
    fun `phone numbers are cleaned up`() {
        assertEquals("+32470123456", cleanPhone("+32 470/12.34-56"))
        assertTrue(isValidPhone(cleanPhone("0470 12 34 56")))
    }

    @Test
    fun `special signs in a name are fine`() {
        for (name in listOf("Zoë", "O'Brien", "Jean-Pierre", "Ben & Mom")) assertTrue(isValidName(name), name)
    }
}

// These tests NEED the database. Without DB_URL they are skipped.
class SignUpDatabaseTest {

    private val email = "${UUID.randomUUID()}@example.com"

    @BeforeTest
    fun needsDatabase() {
        assumeTrue(System.getenv("DB_URL") != null, "DB_URL is not set, so the database tests are skipped")
    }

    @AfterTest
    fun deleteAccount() {
        if (System.getenv("DB_URL") == null) return
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("DELETE FROM accounts WHERE email = ?").use { stmt ->
                stmt.setString(1, email)
                stmt.executeUpdate()
            }
        }
    }

    @Test
    fun `new account is saved without the real password`() {
        assertEquals(UserSignUpResult.USER_SIGNUP_SUCCES, signUp("  Ben ", email, "+32 470 12 34 56", GOOD_PASSWORD))

        val account = assertNotNull(AccountRepository.findByEmail(email))
        assertEquals("Ben", account.name)
        assertEquals("+32470123456", account.phone)
        assertFalse(account.passwordHash.contains(GOOD_PASSWORD))
    }

    @Test
    fun `same email can not sign up twice, also not in capitals`() {
        signUp("Ben", email, "+32470123456", GOOD_PASSWORD)
        assertEquals(UserSignUpResult.EMAIL_ALREADY_TAKEN, signUp("Tom", email.uppercase(), "+32470999999", GOOD_PASSWORD))
        assertEquals("Ben", AccountRepository.findByEmail(email)?.name)
    }

    @Test
    fun `you can log in after signing up`() {
        signUp("Ben", email, "+32470123456", GOOD_PASSWORD)

        assertIs<UserLoginResult.USER_LOGIN_SUCCES>(login(" ${email.uppercase()} ", GOOD_PASSWORD))
        assertEquals(UserLoginResult.INVALID_CREDENTIALS, login(email, "wrong-password"))
    }

    @Test
    fun `an unknown email gives the same error as a wrong password`() {
        // Nobody signed up with this email. The second one is the password behind FAKE_HASH
        assertEquals(UserLoginResult.INVALID_CREDENTIALS, login(email, GOOD_PASSWORD))
        assertEquals(UserLoginResult.INVALID_CREDENTIALS, login(email, "not-a-real-password"))
    }
}
