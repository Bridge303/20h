import Database.DatabaseConnection
import Functions.createInviteCode
import Repository.InviteCodeRepository
import Repository.OwnerRole
import Security.hashToken
import java.sql.SQLIntegrityConstraintViolationException
import java.util.UUID
import kotlin.test.*
import Classes.InviteCodeResult
import Functions.acceptLink
import Functions.myPendingRequests
import Functions.useInviteCode
import Repository.LinkRepository

class InviteCodeSaveTest : LinkTestBase() {

    // 64 random characters, just as long as a real SHA-256 hash
    private fun fakeHash() = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "")

    private fun savedRoles(accountId: Long): List<String> = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT owner_role FROM invite_code WHERE account_id = ?").use { stmt ->
            stmt.setLong(1, accountId)
            stmt.executeQuery().use { rs ->
                val roles = mutableListOf<String>()
                while (rs.next()) roles.add(rs.getString("owner_role"))
                roles
            }
        }
    }

    @Test
    fun `a saved code has the right owner and role`() {
        InviteCodeRepository.save(grandma, fakeHash(), OwnerRole.supervised, now.plusMinutes(15))
        assertEquals(listOf("supervised"), savedRoles(grandma))
        assertTrue(savedRoles(ben).isEmpty())
    }

    @Test
    fun `grandma can have two codes at once`() {
        InviteCodeRepository.save(grandma, fakeHash(), OwnerRole.supervised, now.plusMinutes(15))
        InviteCodeRepository.save(grandma, fakeHash(), OwnerRole.supervised, now.plusMinutes(15))
        assertEquals(2, savedRoles(grandma).size)
    }

    @Test
    fun `the same hash can not be saved twice`() {
        val hash = fakeHash()
        InviteCodeRepository.save(grandma, hash, OwnerRole.supervised, now.plusMinutes(15))
        assertFailsWith<SQLIntegrityConstraintViolationException> {
            InviteCodeRepository.save(ben, hash, OwnerRole.supervisor, now.plusMinutes(15))
        }
    }
}

class InviteCodeFindTest : LinkTestBase() {

    private fun fakeHash() = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "")

    @Test
    fun `a valid code gives the owner and role`() {
        val hash = fakeHash()
        InviteCodeRepository.save(grandma, hash, OwnerRole.supervised, now.plusMinutes(15))

        val row = InviteCodeRepository.findInviteCode(hash, now)
        assertNotNull(row)
        assertEquals(grandma, row.accountId)
        assertEquals(OwnerRole.supervised, row.ownerRole)
    }

    @Test
    fun `an unknown code gives null`() {
        assertNull(InviteCodeRepository.findInviteCode(fakeHash(), now))
    }

    @Test
    fun `an expired code gives null`() {
        val hash = fakeHash()
        InviteCodeRepository.save(grandma, hash, OwnerRole.supervised, now.minusMinutes(1))
        assertNull(InviteCodeRepository.findInviteCode(hash, now))
    }
}

class InviteCodeUseTest : LinkTestBase() {

    private fun savedCode(): String {
        val hash = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "")
        InviteCodeRepository.save(grandma, hash, OwnerRole.supervised, now.plusMinutes(15))
        return hash
    }

    @Test
    fun `a code works only once`() {
        val hash = savedCode()
        assertTrue(InviteCodeRepository.use(hash))
        assertFalse(InviteCodeRepository.use(hash))
        assertNull(InviteCodeRepository.findInviteCode(hash, now))
    }

    @Test
    fun `when ten people use a code at once only one succeeds`() {
        val hash = savedCode()
        val pool = java.util.concurrent.Executors.newFixedThreadPool(10)
        try {
            val tasks = List(10) { java.util.concurrent.Callable { InviteCodeRepository.use(hash) } }
            assertEquals(1, pool.invokeAll(tasks).count { it.get() })
        } finally {
            pool.shutdown()
        }
    }
}

class CreateInviteCodeTest : LinkTestBase() {

    private fun loginAs(accountId: Long) = sessionFor(makeUser(accountId.toInt()))

    @Test
    fun `the code belongs to the person who is logged in`() {
        val code = createInviteCode(OwnerRole.supervised, loginAs(grandma))
        val row = InviteCodeRepository.findInviteCode(hashToken(code), now)
        assertNotNull(row)
        assertEquals(grandma, row.accountId)
        assertEquals(OwnerRole.supervised, row.ownerRole)
    }

    @Test
    fun `only the hash is saved`() {
        val code = createInviteCode(OwnerRole.supervised, loginAs(grandma))
        assertEquals(12, code.length)
        assertNull(InviteCodeRepository.findInviteCode(code, now))
    }

    @Test
    fun `a code works for 15 minutes`() {
        val hash = hashToken(createInviteCode(OwnerRole.supervised, loginAs(grandma)))
        assertNotNull(InviteCodeRepository.findInviteCode(hash, now.plusMinutes(14)))
        assertNull(InviteCodeRepository.findInviteCode(hash, now.plusMinutes(16)))
    }
}

class UseInviteCodeTest : LinkTestBase() {

    private fun loginAs(accountId: Long) = sessionFor(makeUser(accountId.toInt()))
    private fun grandmasCode() = createInviteCode(OwnerRole.supervised, loginAs(grandma))

    @Test
    fun `ben becomes the supervisor but grandma still has to accept`() {
        assertEquals(InviteCodeResult.REQUEST_SENT, useInviteCode(grandmasCode(), loginAs(ben)))
        val request = myPendingRequests(loginAs(grandma)).single()
        assertEquals(ben, request.supervisorId)
        assertEquals(grandma, request.supervisedId)
    }

    @Test
    fun `it also works the other way round`() {
        val code = createInviteCode(OwnerRole.supervisor, loginAs(ben))
        assertEquals(InviteCodeResult.REQUEST_SENT, useInviteCode(code, loginAs(grandma)))
        val request = myPendingRequests(loginAs(ben)).single()
        assertEquals(ben, request.supervisorId)
        assertEquals(grandma, request.supervisedId)
    }

    @Test
    fun `a second person can not use the same code`() {
        val code = grandmasCode()
        useInviteCode(code, loginAs(ben))
        assertEquals(InviteCodeResult.WRONG_CODE, useInviteCode(code, loginAs(stranger)))
    }

    @Test
    fun `using your own code fails and does not use it up`() {
        val code = grandmasCode()
        assertEquals(InviteCodeResult.OWN_CODE, useInviteCode(code, loginAs(grandma)))
        assertEquals(InviteCodeResult.REQUEST_SENT, useInviteCode(code, loginAs(ben)))
    }

    @Test
    fun `small letters and dashes are fine`() {
        val typed = grandmasCode().lowercase().chunked(4).joinToString("-")
        assertEquals(InviteCodeResult.REQUEST_SENT, useInviteCode(typed, loginAs(ben)))
    }

    @Test
    fun `an existing link gives ALREADY_LINKED`() {
        makeAcceptedLink(ben, grandma)
        assertEquals(InviteCodeResult.ALREADY_LINKED, useInviteCode(grandmasCode(), loginAs(ben)))
    }

    @Test
    fun `the sixth try is blocked`() {
        val code = grandmasCode()
        repeat(5) { assertEquals(InviteCodeResult.WRONG_CODE, useInviteCode("WRONG", loginAs(ben))) }
        assertEquals(InviteCodeResult.TOO_MANY_TRIES, useInviteCode(code, loginAs(ben)))
    }

    @Test
    fun `only the owner of the code can accept the request`() {
        useInviteCode(grandmasCode(), loginAs(ben))

        assertFalse(acceptLink(ben, grandma, loginAs(ben)))
        assertTrue(LinkRepository.findSupervisorsOf(grandma).isEmpty())

        assertTrue(acceptLink(ben, grandma, loginAs(grandma)))
        assertEquals(ben, LinkRepository.findSupervisorsOf(grandma).single().supervisorId)
    }

    @Test
    fun `an expired code gives the same result as a wrong one`() {
        InviteCodeRepository.save(grandma, hashToken("EXPIREDCODE2"), OwnerRole.supervised, now.minusMinutes(1))
        assertEquals(InviteCodeResult.WRONG_CODE, useInviteCode("EXPIREDCODE2", loginAs(ben)))
    }
}