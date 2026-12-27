import Database.DatabaseConnection
import Functions.alertWhenNoActivityDetected
import Functions.checkLatestLocation
import Repository.AccountRepository
import Repository.LinkRepository
import Repository.LocationRepository
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.sql.SQLIntegrityConstraintViolationException
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.*

// Tests for the links: who supervises who, who may see a location and who gets an alert.
// These tests NEED the database (DB_URL, DB_USER, DB_PASSWORD). Without DB_URL they are skipped.
// Run with: .\gradlew test

// Shared by every class below. Makes new accounts before each test and deletes them afterward.
abstract class LinkTestBase {

    private val createdAccounts = mutableListOf<Long>()
    protected val now: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC)

    protected var ben = 0L
    protected var grandma = 0L
    protected var stranger = 0L

    @BeforeTest
    fun makeAccounts() {
        assumeTrue(System.getenv("DB_URL") != null, "DB_URL is not set, so the database tests are skipped")
        ben = newAccount("Ben")
        grandma = newAccount("Grandma")
        stranger = newAccount("Stranger")
    }

    // Deleting an account also deletes its links and locations (ON DELETE CASCADE)
    @AfterTest
    fun deleteAccounts() {
        if (createdAccounts.isEmpty()) return
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("DELETE FROM accounts WHERE id = ?").use { stmt ->
                for (id in createdAccounts) {
                    stmt.setLong(1, id)
                    stmt.executeUpdate()
                }
            }
        }
    }

    protected fun newAccount(name: String): Long {
        val id = AccountRepository.create(
            name = name,
            email = "${UUID.randomUUID()}@example.com",
            phone = "+32400000000",
            passwordHash = "no-real-hash"       // real hashing is slow on purpose
        )
        createdAccounts.add(id)
        return id
    }

    // The supervisor asks, the supervised person accepts
    protected fun makeAcceptedLink(supervisor: Long, supervised: Long) {
        LinkRepository.request(supervisor, supervised, requestedBy = supervisor)
        assertTrue(LinkRepository.accept(supervisor, supervised, acceptedBy = supervised))
    }

    protected fun saveLocation(account: Long, hoursAgo: Long) {
        LocationRepository.create(account, 50.8, 4.5, null, now.minusHours(hoursAgo))
    }
}

class LinkRequestTest : LinkTestBase() {

    @Test
    fun `a request does not make someone a supervisor yet`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertTrue(LinkRepository.findSupervisorsOf(grandma).isEmpty())
    }

    @Test
    fun `the same link can not be requested twice`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertFailsWith<SQLIntegrityConstraintViolationException> {
            LinkRepository.request(ben, grandma, requestedBy = ben)
        }
    }

    @Test
    fun `nobody can supervise themselves`() {
        assertFailsWith<IllegalArgumentException> { LinkRepository.request(ben, ben, requestedBy = ben) }
    }

    @Test
    fun `a stranger can not request a link between two other people`() {
        assertFailsWith<IllegalArgumentException> { LinkRepository.request(ben, grandma, requestedBy = stranger) }
    }

    @Test
    fun `two people can supervise each other`() {
        makeAcceptedLink(ben, grandma)
        makeAcceptedLink(grandma, ben)

        assertEquals(listOf(ben), LinkRepository.findSupervisorsOf(grandma).map { it.supervisorId })
        assertEquals(listOf(grandma), LinkRepository.findSupervisorsOf(ben).map { it.supervisorId })
    }
}

class LinkAcceptTest : LinkTestBase() {

    @Test
    fun `you can not accept your own request`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertFalse(LinkRepository.accept(ben, grandma, acceptedBy = ben))
        assertTrue(LinkRepository.findSupervisorsOf(grandma).isEmpty())
    }

    @Test
    fun `a stranger can not accept a request`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertFailsWith<IllegalArgumentException> { LinkRepository.accept(ben, grandma, acceptedBy = stranger) }
        assertTrue(LinkRepository.findSupervisorsOf(grandma).isEmpty())
    }

    @Test
    fun `the other person can accept, but only once`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertTrue(LinkRepository.accept(ben, grandma, acceptedBy = grandma))
        assertEquals(listOf(ben), LinkRepository.findSupervisorsOf(grandma).map { it.supervisorId })
        assertFalse(LinkRepository.accept(ben, grandma, acceptedBy = grandma))
    }
}

class LinkLocationTest : LinkTestBase() {

    @Test
    fun `location is hidden until the supervised person turns it on`() {
        makeAcceptedLink(ben, grandma)
        saveLocation(grandma, hoursAgo = 0)

        assertFalse(LinkRepository.canSeeLocation(ben, grandma))
        assertNull(checkLatestLocation(ben, grandma))

        assertTrue(LinkRepository.setLocationSharing(ben, grandma, changedBy = grandma, enabled = true))
        assertTrue(LinkRepository.canSeeLocation(ben, grandma))
        assertEquals(grandma, checkLatestLocation(ben, grandma)?.accountId)
    }

    @Test
    fun `location is hidden again after sharing is turned off`() {
        makeAcceptedLink(ben, grandma)
        saveLocation(grandma, hoursAgo = 0)
        LinkRepository.setLocationSharing(ben, grandma, changedBy = grandma, enabled = true)
        assertNotNull(checkLatestLocation(ben, grandma))

        LinkRepository.setLocationSharing(ben, grandma, changedBy = grandma, enabled = false)
        assertNull(checkLatestLocation(ben, grandma))
    }

    @Test
    fun `supervisor can not turn location sharing on`() {
        makeAcceptedLink(ben, grandma)
        assertFailsWith<IllegalArgumentException> {
            LinkRepository.setLocationSharing(ben, grandma, changedBy = ben, enabled = true)
        }
        assertFalse(LinkRepository.canSeeLocation(ben, grandma))
    }

    @Test
    fun `sharing can not be turned on while the request is still pending`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertFalse(LinkRepository.setLocationSharing(ben, grandma, changedBy = grandma, enabled = true))
        assertFalse(LinkRepository.canSeeLocation(ben, grandma))
    }

    @Test
    fun `sharing only works in one direction and never for strangers`() {
        makeAcceptedLink(ben, grandma)
        LinkRepository.setLocationSharing(ben, grandma, changedBy = grandma, enabled = true)
        saveLocation(grandma, hoursAgo = 0)
        saveLocation(ben, hoursAgo = 0)

        assertNull(checkLatestLocation(grandma, ben))
        assertNull(checkLatestLocation(stranger, grandma))
    }
}

class LinkAlertTest : LinkTestBase() {

    @Test
    fun `supervisor gets an alert after 20 hours without activity`() {
        makeAcceptedLink(ben, grandma)
        saveLocation(grandma, hoursAgo = 21)
        assertEquals(listOf(ben), alertWhenNoActivityDetected(grandma))
    }

    @Test
    fun `no alert after new activity`() {
        makeAcceptedLink(ben, grandma)
        saveLocation(grandma, hoursAgo = 21)
        saveLocation(grandma, hoursAgo = 0)
        assertTrue(alertWhenNoActivityDetected(grandma).isEmpty())
    }

    @Test
    fun `no alert for someone whose link is still pending`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        saveLocation(grandma, hoursAgo = 21)
        assertTrue(alertWhenNoActivityDetected(grandma).isEmpty())
    }

    @Test
    fun `every supervisor has their own time limit`() {
        val mom = newAccount("Mom")
        makeAcceptedLink(ben, grandma)      // keeps the default of 20 hours
        makeAcceptedLink(mom, grandma)
        assertTrue(LinkRepository.setInactivityThreshold(mom, grandma, changedBy = mom, hours = 12))

        saveLocation(grandma, hoursAgo = 15)
        assertEquals(listOf(mom), alertWhenNoActivityDetected(grandma))
    }

    @Test
    fun `only the supervisor can change the time limit`() {
        makeAcceptedLink(ben, grandma)
        assertFailsWith<IllegalArgumentException> {
            LinkRepository.setInactivityThreshold(ben, grandma, changedBy = grandma, hours = 48)
        }
    }

    @Test
    fun `time limit must be between 1 and 72 hours`() {
        makeAcceptedLink(ben, grandma)
        for (hours in listOf(0, 73)) {
            assertFailsWith<IllegalArgumentException> {
                LinkRepository.setInactivityThreshold(ben, grandma, changedBy = ben, hours = hours)
            }
        }
    }
}