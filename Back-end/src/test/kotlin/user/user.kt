import Classes.*
import Security.PasswordHasher
import Security.SessionStore
import kotlin.test.*

// Tests for the User class itself: identity, joining a family and changing the password.

class UserIdentityTest {

    // Like the same person loaded from the database twice
    @Test
    fun `two objects with the same ID count as the same user`() {
        assertEquals(makeUser(1), makeUser(1))
        assertEquals(makeUser(1).hashCode(), makeUser(1).hashCode())
        assertNotEquals(makeUser(1), makeUser(2))
    }

    @Test
    fun `isOwnSession only accepts the session of this user`() {
        val user = makeUser(1)
        assertTrue(user.isOwnSession(sessionFor(user)))
        assertFalse(user.isOwnSession(sessionFor(makeUser(2))))
    }
}

class UserFamilyTest {

    private val owner = makeUser(1)
    private val user = makeUser(2)
    private val tree = FamilyTree(owner)

    @Test
    fun `accepted family is added to the users familys`() {
        tree.inviteToFamily(user, FamilyInviteRole.MEMBER, sessionFor(owner))

        assertEquals(FamilyActionResult.SUCCESS, user.acceptInviteToFamilyTree(tree, sessionFor(user)))
        assertEquals(listOf(tree), user.familys)
        assertTrue(tree.isInTree(user.user_ID))
    }

    @Test
    fun `accepting without an invite adds nothing`() {
        assertEquals(FamilyActionResult.NO_PENDING_INVITE, user.acceptInviteToFamilyTree(tree, sessionFor(user)))
        assertTrue(user.familys.isEmpty())
        assertFalse(tree.isInTree(user.user_ID))
    }

    @Test
    fun `accepting with someone elses session is refused`() {
        tree.inviteToFamily(user, FamilyInviteRole.MEMBER, sessionFor(owner))

        assertEquals(FamilyActionResult.UNAUTHORIZED, user.acceptInviteToFamilyTree(tree, sessionFor(owner)))
        assertTrue(user.familys.isEmpty())
        assertFalse(tree.isInTree(user.user_ID))
    }
}
// pswchange test is in LinkSecurity