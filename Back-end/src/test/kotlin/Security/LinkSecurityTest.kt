import Classes.PasswordChangeResult
import Classes.UserLoginResult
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
import Functions.acceptLink
import Functions.changePassword
import Functions.latestLocationOf
import Functions.login
import Functions.myPendingRequests
import Functions.setMyInactivityThreshold
import Functions.setMyLocationSharing
import Functions.removeLink
import Functions.saveMyLocation
import Security.PasswordHasher
import Security.SessionStore
import Security.isStrongPassword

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

    // Pretends the link was accepted some hours ago
    private fun acceptedHoursAgo(supervisor: Long, supervised: Long, hours: Long) {
        DatabaseConnection.withConnection { conn ->
            conn.prepareStatement("UPDATE links SET accepted_at = ? WHERE supervisor_id = ? AND supervised_id = ?").use { stmt ->
                stmt.setObject(1, now.minusHours(hours))
                stmt.setLong(2, supervisor)
                stmt.setLong(3, supervised)
                assertEquals(1, stmt.executeUpdate())
            }
        }
    }

    @Test
    fun `no alert for a new link that has no location yet`() {
        makeAcceptedLink(ben, grandma)
        acceptedHoursAgo(ben, grandma, 19)
        assertTrue(alertWhenNoActivityDetected(grandma).isEmpty())
    }

    @Test
    fun `alert when a location was never sent`() {
        makeAcceptedLink(ben, grandma)
        acceptedHoursAgo(ben, grandma, 21)
        assertEquals(listOf(ben), alertWhenNoActivityDetected(grandma))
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

//testing security on the linking of 2 acc.
class LinkSessionTest : LinkTestBase() {

    private fun loginAs(accountId: Long) = sessionFor(makeUser(accountId.toInt()))

    @Test
    fun `ben can not accept his own request`() { // Test's if the user sending the link request can accept it himself (should be false)
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertFalse(acceptLink(ben, grandma, loginAs(ben)))
        assertTrue(LinkRepository.findSupervisorsOf(grandma).isEmpty())
    }

    @Test
    fun `grandma can accept the request`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertTrue(acceptLink(ben, grandma, loginAs(grandma)))
        assertEquals(listOf(ben), LinkRepository.findSupervisorsOf(grandma).map { it.supervisorId })
    }

    @Test
    fun `a stranger can not request a link for two other people`() {
        assertFailsWith<IllegalArgumentException> { LinkRepository.request(ben, grandma, requestedBy = stranger) }
    }

    @Test
    fun `only grandma can share her location`() {
        makeAcceptedLink(ben, grandma)

        assertFalse(setMyLocationSharing(ben, true, loginAs(ben)))
        assertFalse(LinkRepository.canSeeLocation(ben, grandma))

        assertTrue(setMyLocationSharing(ben, true, loginAs(grandma)))
        assertTrue(LinkRepository.canSeeLocation(ben, grandma))
    }

    @Test
    fun `only ben can change his alert hours`() {
        makeAcceptedLink(ben, grandma)

        assertFalse(setMyInactivityThreshold(grandma, 48, loginAs(grandma)))
        assertTrue(setMyInactivityThreshold(grandma, 12, loginAs(ben)))
        assertEquals(12, LinkRepository.findSupervisorsOf(grandma).single().inactivityThreshold)
    }
}

class LinkRemoveTest : LinkTestBase() {

    private fun loginAs(accountId: Long) = sessionFor(makeUser(accountId.toInt()))

    @Test
    fun `grandma can decline a request`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertTrue(removeLink(ben, grandma, loginAs(grandma)))
        assertFalse(acceptLink(ben, grandma, loginAs(grandma)))     // nothing left to accept
    }

    @Test
    fun `ben can take back his own request`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertTrue(removeLink(ben, grandma, loginAs(ben)))
        LinkRepository.request(ben, grandma, requestedBy = ben)                     // asking again works
    }

    @Test
    fun `after removing the link ben can not see the location`() {
        makeAcceptedLink(ben, grandma)
        setMyLocationSharing(ben, true, loginAs(grandma))
        assertTrue(LinkRepository.canSeeLocation(ben, grandma))

        assertTrue(removeLink(ben, grandma, loginAs(grandma)))
        assertFalse(LinkRepository.canSeeLocation(ben, grandma))
    }

    @Test
    fun `a stranger can not remove a link`() {
        makeAcceptedLink(ben, grandma)
        assertFailsWith<IllegalArgumentException> { removeLink(ben, grandma, loginAs(stranger)) }
        assertEquals(1, LinkRepository.findSupervisorsOf(grandma).size)
    }

    @Test
    fun `removing one direction keeps the other`() {
        makeAcceptedLink(ben, grandma)
        makeAcceptedLink(grandma, ben)

        assertTrue(removeLink(ben, grandma, loginAs(grandma)))
        assertTrue(LinkRepository.findSupervisorsOf(grandma).isEmpty())
        assertEquals(1, LinkRepository.findSupervisorsOf(ben).size)
    }
}

class LinkPendingTest : LinkTestBase() {

    private fun loginAs(accountId: Long) = sessionFor(makeUser(accountId.toInt()))

    @Test
    fun `grandma sees the request and ben does not see his own`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertEquals(ben, myPendingRequests(loginAs(grandma)).single().supervisorId)
        assertTrue(myPendingRequests(loginAs(ben)).isEmpty())
    }

    @Test
    fun `it also works when ben asks grandma to supervise him`() {
        LinkRepository.request(grandma, ben, requestedBy = ben)
        assertEquals(ben, myPendingRequests(loginAs(grandma)).single().supervisedId) //single gives you the only item in a list, and fails if there are zero or more than one.
        assertTrue(myPendingRequests(loginAs(ben)).isEmpty())
    }

    @Test
    fun `an accepted request is no longer pending`() {
        makeAcceptedLink(ben, grandma)
        assertTrue(myPendingRequests(loginAs(grandma)).isEmpty())
    }

    @Test
    fun `a stranger sees nothing`() {
        LinkRepository.request(ben, grandma, requestedBy = ben)
        assertTrue(myPendingRequests(loginAs(stranger)).isEmpty())
    }

    @Test
    fun `only an allowed supervisor gets the location`() {
        makeAcceptedLink(ben, grandma)
        saveLocation(grandma, hoursAgo = 0)
        assertNull(latestLocationOf(grandma, loginAs(ben)))         // sharing is still off

        setMyLocationSharing(ben, true, loginAs(grandma))
        assertEquals(grandma, latestLocationOf(grandma, loginAs(ben))?.accountId)
        assertNull(latestLocationOf(grandma, loginAs(stranger)))
    }
}

class PasswordChangeTest : LinkTestBase() {

    // Gives grandma a real password and logs her in. Returns her token.
    private fun loginGrandma(): String {
        AccountRepository.updatePasswordHash(grandma, PasswordHasher.hash("old-password".toCharArray()))
        return SessionStore.createSession(grandma.toInt())
    }

    private fun canLogin(password: String): Boolean {
        val email = AccountRepository.findById(grandma)!!.email
        return login(email, password) is UserLoginResult.USER_LOGIN_SUCCES
    }

    @Test
    fun `after a change only the new password works`() {
        val session = SessionStore.findSession(loginGrandma())!!
        assertEquals(PasswordChangeResult.PASSWORD_CHANGED, changePassword("old-password".toCharArray(), "new-password".toCharArray(), session))
        assertFalse(canLogin("old-password"))
        assertTrue(canLogin("new-password"))
    }

    @Test
    fun `a wrong current password changes nothing`() {
        val session = SessionStore.findSession(loginGrandma())!!
        assertEquals(PasswordChangeResult.WRONG_PASSWORD, changePassword("a-guess".toCharArray(), "new-password".toCharArray(), session))
        assertTrue(canLogin("old-password"))
    }

    @Test
    fun `a weak new password changes nothing`() {
        val session = SessionStore.findSession(loginGrandma())!!
        assertEquals(PasswordChangeResult.WEAK_PASSWORD, changePassword("old-password".toCharArray(), "short".toCharArray(), session))
        assertTrue(canLogin("old-password"))
    }

    @Test
    fun `after 5 wrong tries even the right password has to wait`() {
        val session = SessionStore.findSession(loginGrandma())!!
        repeat(5) {
            assertEquals(PasswordChangeResult.WRONG_PASSWORD, changePassword("a-guess".toCharArray(), "new-password".toCharArray(), session))
        }
        assertEquals(PasswordChangeResult.TOO_MANY_TRIES, changePassword("old-password".toCharArray(), "new-password".toCharArray(), session))
        assertTrue(canLogin("old-password"))        // normal login is not blocked by this
    }

    @Test
    fun `changing the password logs out everywhere`() {
        val token = loginGrandma()
        val session = SessionStore.findSession(token)!!
        changePassword("old-password".toCharArray(), "new-password".toCharArray(), session)
        assertNull(SessionStore.findSession(token))
    }
}

class PasswordRulesTest {

    // For tests where the email doesn't matter
    private fun strong(password: String) = isStrongPassword(password.toCharArray(), "grandma@example.com")

    @Test
    fun `length must be between 12 and 128`() {
        assertFalse(strong("kx7-qmz-4vw"))                // 11
        assertTrue(strong("kx7-qmz-4vwp"))                // 12

        val long = (1..100).joinToString("")     // 123456789101112...
        assertTrue(strong(long.take(128)))       // 128
        assertFalse(strong(long.take(129)))      // 129
    }

    @Test
    fun `at least 5 different characters`() {
        assertFalse(strong("as3dda3sad3s"))   // 12 long, 4 different, no repeating piece
        assertTrue(strong("asd3ffd3asfa"))    // 12 long, 5 different, no repeating piece
    }

    @Test
    fun `common passwords are refused, also with capitals`() {
        assertFalse(strong("password1234"))
        assertFalse(strong("PassWord1234"))
        assertFalse(strong("wachtwoord12"))
        assertFalse(strong("wachtwoord123"))
        assertFalse(strong("welkom123456"))
    }

    @Test
    fun `your own email is refused, also with capitals`() {
        assertFalse(isStrongPassword("ben@example.com".toCharArray(), "Ben@Example.com"))
        assertFalse(isStrongPassword("Ben@Example.com".toCharArray(), "ben@example.com"))
        // Same password, other email: so it was really the email rule that refused it
        assertTrue(isStrongPassword("ben@example.com".toCharArray(), "tom@example.com"))
    }

    @Test
    fun `capitals don't count as different characters`() {
        assertFalse(strong("AaBbCcAaBbCc"))
    }

    @Test
    fun `the name in your email is refused inside a password`() {
        assertFalse(isStrongPassword("damianpavlosek1".toCharArray(), "DamianPavlosek@example.com"))
        assertFalse(isStrongPassword("xx-damianpavlosek".toCharArray(), "damianpavlosek@example.com"))
        // "jo" is too short to count, or half of all passwords would be refused
        assertTrue(isStrongPassword("major-banjo-river".toCharArray(), "jo@example.com"))
    }

    @Test
    fun `a repeating piece is refused`() {
        assertFalse(strong("password1password1"))
        assertFalse(strong("kx7q-m4v".repeat(2)))
    }

    @Test
    fun `a common word with numbers around it is refused`() {
        assertFalse(strong("welcome98765432"))
        assertFalse(strong("98765432welcome!"))
        assertTrue(strong("welcome-purple-river"))   // more than just the common word
    }
}

class SaveLocationTest : LinkTestBase() {

    private fun sessionOf(account: Long) =
        SessionStore.findSession(SessionStore.createSession(account.toInt()))!!

    @Test
    fun `a valid location is saved for the logged-in user`() {
        assertTrue(saveMyLocation(50.8, 4.4, 20, sessionOf(grandma)))

        val saved = LocationRepository.findByAccountId(grandma)
        assertNotNull(saved)
        assertEquals(50.8, saved.latitude)
        assertEquals(4.4, saved.longitude)
        assertEquals(20, saved.errorRadius)
    }

    @Test
    fun `a location without a radius is saved`() {
        assertTrue(saveMyLocation(50.8, 4.4, null, sessionOf(grandma)))

        val saved = LocationRepository.findByAccountId(grandma)
        assertNotNull(saved)
        assertNull(saved.errorRadius)
    }

    @Test
    fun `an impossible latitude is refused`() {
        assertFalse(saveMyLocation(90.1, 4.4, 20, sessionOf(grandma)))
        assertFalse(saveMyLocation(-90.1, 4.4, 20, sessionOf(grandma)))
        assertNull(LocationRepository.findByAccountId(grandma))
    }

    @Test
    fun `an impossible longitude is refused`() {
        assertFalse(saveMyLocation(50.8, 180.1, 20, sessionOf(grandma)))
        assertFalse(saveMyLocation(50.8, -180.1, 20, sessionOf(grandma)))
        assertNull(LocationRepository.findByAccountId(grandma))
    }

    @Test
    fun `an impossible radius is refused`() {
        assertFalse(saveMyLocation(50.8, 4.4, -1, sessionOf(grandma)))
        assertFalse(saveMyLocation(50.8, 4.4, 65536, sessionOf(grandma)))
        assertNull(LocationRepository.findByAccountId(grandma))
    }

    @Test
    fun `the edges of the map and the radius are allowed`() {
        assertTrue(saveMyLocation(90.0, 180.0, 0, sessionOf(grandma)))
        assertTrue(saveMyLocation(-90.0, -180.0, 65535, sessionOf(grandma)))
    }
}
