import Repository.SessionsRepository
import java.sql.SQLIntegrityConstraintViolationException
import java.util.UUID
import kotlin.test.*

class SessionsRepositoryTest : LinkTestBase() {

    // 64 random characters, just as long as a real SHA-256 hash
    private fun fakeHash() = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "")

    // Saves a session that is valid for 30 days and returns its hash
    private fun savedSession(accountId: Long): String {
        val hash = fakeHash()
        SessionsRepository.create(accountId, hash, now.plusDays(30))
        return hash
    }

    // ---------- save + findSession ----------

    @Test
    fun `a valid session gives the right account`() {
        val hash = savedSession(grandma)
        savedSession(ben)

        val row = SessionsRepository.findSession(hash, now)
        assertNotNull(row)
        assertEquals(grandma, row.accountId)
    }

    @Test
    fun `an unknown hash gives null`() {
        savedSession(grandma)
        assertNull(SessionsRepository.findSession(fakeHash(), now))
    }

    @Test
    fun `a session stops working after it expires`() {
        val hash = fakeHash()
        SessionsRepository.create(grandma, hash, now.plusMinutes(15))

        assertNotNull(SessionsRepository.findSession(hash, now.plusMinutes(14)))
        assertNull(SessionsRepository.findSession(hash, now.plusMinutes(16)))
    }

    @Test
    fun `the same hash can not be saved twice`() {
        val hash = savedSession(grandma)
        assertFailsWith<SQLIntegrityConstraintViolationException> {
            SessionsRepository.create(ben, hash, now.plusDays(30))
        }
    }

    // ---------- endSession ----------

    @Test
    fun `logging out one phone keeps the other phone logged in`() {
        val phone = savedSession(grandma)
        val tablet = savedSession(grandma)

        SessionsRepository.endSession(phone)

        assertNull(SessionsRepository.findSession(phone, now))
        assertNotNull(SessionsRepository.findSession(tablet, now))
    }

    @Test
    fun `logging out with an unknown hash changes nothing`() {
        val hash = savedSession(grandma)
        SessionsRepository.endSession(fakeHash())
        assertNotNull(SessionsRepository.findSession(hash, now))
    }

    // ---------- endAllSessions ----------

    @Test
    fun `ending all sessions logs out every phone of only that account`() {
        val phone = savedSession(grandma)
        val tablet = savedSession(grandma)
        val bensPhone = savedSession(ben)

        SessionsRepository.endAllSessions(grandma)

        assertNull(SessionsRepository.findSession(phone, now))
        assertNull(SessionsRepository.findSession(tablet, now))
        assertNotNull(SessionsRepository.findSession(bensPhone, now))
    }
}