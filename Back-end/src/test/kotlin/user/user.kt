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

class UserPasswordTest {

    private val old_password = "old-password"
    private val new_password = "new-password"

    @Test
    fun `password changes and all sessions end`() {
        val user = makeUser(801, old_password)
        val token = SessionStore.createSession(user.user_ID)
        val session = SessionStore.findSession(token)!!

        assertTrue(user.changeUserPassword(old_password.toCharArray(), new_password.toCharArray(), session))
        assertTrue(PasswordHasher.verify(new_password.toCharArray(), user.password_hash))
        assertFalse(PasswordHasher.verify(old_password.toCharArray(), user.password_hash))
        assertNull(SessionStore.findSession(token))      // logged out everywhere
    }

    @Test
    fun `wrong current password changes nothing`() {
        val user = makeUser(802, old_password)
        val hash_before = user.password_hash

        assertFalse(user.changeUserPassword("wrong".toCharArray(), new_password.toCharArray(), sessionFor(user)))
        assertEquals(hash_before, user.password_hash)
    }

    @Test
    fun `someone elses session can not change the password`() {
        val user = makeUser(803, old_password)
        val hash_before = user.password_hash

        assertFalse(user.changeUserPassword(old_password.toCharArray(), new_password.toCharArray(), sessionFor(makeUser(804))))
        assertEquals(hash_before, user.password_hash)
    }
}
