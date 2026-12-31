import Database.DatabaseConnection
import Security.SessionStore
import Security.hashToken
import java.time.Duration
import java.time.Instant
import kotlin.test.*

// Tests for logging in and out with a token. They NEED the database, like all tests on LinkTestBase.
class SessionStoreTest : LinkTestBase() {

    private fun savedHashes(accountId: Long): List<String> = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT token_hash FROM sessions WHERE account_id = ?").use { stmt ->
            stmt.setLong(1, accountId)
            stmt.executeQuery().use { rs ->
                val hashes = mutableListOf<String>()
                while (rs.next()) hashes.add(rs.getString("token_hash"))
                hashes
            }
        }
    }

    @Test
    fun `token gives back the session of the right user`() {
        val token = SessionStore.createSession(grandma.toInt())
        SessionStore.createSession(ben.toInt())
        assertEquals(grandma.toInt(), SessionStore.findSession(token)?.user_ID)
    }

    @Test
    fun `unknown token gives no session`() {
        assertNull(SessionStore.findSession("not-a-real-token"))
    }

    @Test
    fun `only the hash of the token is saved`() {
        val token = SessionStore.createSession(grandma.toInt())
        assertEquals(listOf(hashToken(token)), savedHashes(grandma))
    }

    @Test
    fun `a stolen hash does not work as a token`() {
        val token = SessionStore.createSession(grandma.toInt())
        assertNull(SessionStore.findSession(hashToken(token)))
    }

    @Test
    fun `a session ends 30 days after login`() {
        val token = SessionStore.createSession(grandma.toInt())
        val session = SessionStore.findSession(token)!!

        val expected = Instant.now().plus(Duration.ofDays(30))
        val difference = Duration.between(session.expires_at, expected).abs()
        assertTrue(difference < Duration.ofMinutes(1), "The end date is $difference off")
    }

    @Test
    fun `token stops working after logout`() {
        val token = SessionStore.createSession(grandma.toInt())
        SessionStore.endSession(token)
        assertNull(SessionStore.findSession(token))
    }

    @Test
    fun `log out everywhere only ends the sessions of that user`() {
        val phone = SessionStore.createSession(grandma.toInt())
        val tablet = SessionStore.createSession(grandma.toInt())
        val bensPhone = SessionStore.createSession(ben.toInt())

        SessionStore.endAllSessionsForUser(grandma.toInt())

        assertNull(SessionStore.findSession(phone))
        assertNull(SessionStore.findSession(tablet))
        assertNotNull(SessionStore.findSession(bensPhone))
    }
}
