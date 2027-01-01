import Classes.InviteCodeResult
import Database.DatabaseConnection
import Functions.createInviteCode
import Functions.useInviteCode
import Repository.InviteCodeRepository
import Repository.OwnerRole
import Security.hashToken
import kotlin.test.*

class InviteCodeCleanupTest : LinkTestBase() {

    private fun loginAs(accountId: Long) = sessionFor(makeUser(accountId.toInt()))

    // Looks at the table itself, because findInviteCode already hides expired codes
    private fun isInTable(codeHash: String): Boolean = DatabaseConnection.withConnection { conn ->
        conn.prepareStatement("SELECT 1 FROM invite_code WHERE code_hash = ?").use { stmt ->
            stmt.setString(1, codeHash)
            stmt.executeQuery().use { rs -> rs.next() }
        }
    }

    private fun saveExpiredCode(accountId: Long): String {
        val hash = hashToken("expired-code-of-$accountId")
        InviteCodeRepository.save(accountId, hash, OwnerRole.supervised, now.minusMinutes(1))
        return hash
    }

    @Test
    fun `making a code deletes your expired codes`() {
        val expired = saveExpiredCode(grandma)
        val newCode = createInviteCode(OwnerRole.supervised, loginAs(grandma))
        assertFalse(isInTable(expired))
        assertTrue(isInTable(hashToken(newCode)))
    }

    @Test
    fun `making a code does not touch codes of someone else`() {
        val bensCode = createInviteCode(OwnerRole.supervisor, loginAs(ben))
        val bensExpired = saveExpiredCode(ben)
        createInviteCode(OwnerRole.supervised, loginAs(grandma))
        assertTrue(isInTable(bensExpired))
        assertTrue(isInTable(hashToken(bensCode)))
    }

    @Test
    fun `asking for a new code stops the old one`() {
        val oldCode = createInviteCode(OwnerRole.supervised, loginAs(grandma))
        val newCode = createInviteCode(OwnerRole.supervised, loginAs(grandma))
        assertEquals(InviteCodeResult.WRONG_CODE, useInviteCode(oldCode, loginAs(ben)))
        assertEquals(InviteCodeResult.REQUEST_SENT, useInviteCode(newCode, loginAs(ben)))
    }
}