import Classes.*
import Security.PasswordHasher
import Security.SessionStore
import kotlin.test.*

// Tests for the security fixes. Run with: ./gradlew test

private fun makeUser(id: Int, role: UserRole) = User(
    name = "User$id",
    user_name = "user$id",
    password_hash = PasswordHasher.hash("test-password-$id".toCharArray()),
    email = "user$id@example.com",
    phone_number = "+3240000000$id",
    user_ID = id,
    user_role = role
)

private fun sessionFor(user: User) = SessionStore.findSession(SessionStore.createSession(user.user_ID))!!

class FamilyTreeListProtectionTest {          // FIX 1

    @Test
    fun `changing the returned member list does not change the family`() {
        val owner = makeUser(1, UserRole.CHILD)
        val tree = FamilyTree(owner)
        val copy = tree.family_tree_members as? MutableList<User>
        // The getter returns a fresh copy, so even forcing a cast and adding does nothing to the real family
        copy?.add(makeUser(2, UserRole.PARENT))
        assertTrue(tree.family_tree_members.isEmpty())
        assertFalse(tree.isInTree(2))
    }

    @Test
    fun `list passed to the constructor can not be edited afterwards`() {
        val owner = makeUser(1, UserRole.CHILD)
        val startMembers = mutableListOf<User>()
        val tree = FamilyTree(owner, family_tree_members_par = startMembers)
        startMembers.add(makeUser(3, UserRole.PARENT))
        assertFalse(tree.isInTree(3))
    }
}

class FamilyInviteTest {                      // FIX 2 + 3

    @Test
    fun `invited person is not in the family until they accept`() {
        val owner = makeUser(10, UserRole.CHILD)
        val parent = makeUser(11, UserRole.PARENT)
        val tree = FamilyTree(owner)

        assertEquals(FamilyActionResult.SUCCESS, tree.inviteToFamily(parent, FamilyInviteRole.MEMBER, sessionFor(owner)))
        assertFalse(tree.isInTree(parent.user_ID))
        assertFalse(tree.canSeeLocations(parent.user_ID))

        assertEquals(FamilyActionResult.SUCCESS, tree.acceptInvite(sessionFor(parent)))
        assertTrue(tree.isInTree(parent.user_ID))
        assertTrue(tree.canSeeLocations(parent.user_ID))
    }

    @Test
    fun `outsider can not invite people`() {
        val owner = makeUser(20, UserRole.CHILD)
        val outsider = makeUser(21, UserRole.PARENT)
        val friend = makeUser(22, UserRole.PARENT)
        val tree = FamilyTree(owner)

        assertEquals(FamilyActionResult.UNAUTHORIZED, tree.inviteToFamily(friend, FamilyInviteRole.MEMBER, sessionFor(outsider)))
        assertTrue(tree.pending_invites.isEmpty())
    }

    @Test
    fun `someone else can not accept an invite for the invited person`() {
        val owner = makeUser(30, UserRole.CHILD)
        val invited = makeUser(31, UserRole.PARENT)
        val attacker = makeUser(32, UserRole.PARENT)
        val tree = FamilyTree(owner)
        tree.inviteToFamily(invited, FamilyInviteRole.MEMBER, sessionFor(owner))

        assertEquals(FamilyActionResult.NO_PENDING_INVITE, tree.acceptInvite(sessionFor(attacker)))
        assertFalse(tree.isInTree(attacker.user_ID))
        assertFalse(tree.isInTree(invited.user_ID))
    }

    @Test
    fun `wrapper refuses a session that belongs to someone else`() {
        val owner = makeUser(40, UserRole.CHILD)
        owner.changeUserRole(UserRole.CHILD)
        val other = makeUser(41, UserRole.PARENT)
        val tree = owner.childData!!.getAllChildFamilys().first()

        // `other` tries to act as `owner` by calling owner's function with their own session
        assertEquals(FamilyActionResult.UNAUTHORIZED, owner.childData!!.inviteMemberToFamilyTree(99, tree, sessionFor(other)))
    }

    @Test
    fun `only parents can be invited as admin`() {
        val owner = makeUser(50, UserRole.CHILD)
        val child = makeUser(51, UserRole.CHILD)
        val tree = FamilyTree(owner)
        assertEquals(FamilyActionResult.USER_NOT_PARENT, tree.inviteToFamily(child, FamilyInviteRole.ADMIN, sessionFor(owner)))
    }

    @Test
    fun `admin can only be given to someone who already joined`() {
        val owner = makeUser(60, UserRole.CHILD)
        val parent = makeUser(61, UserRole.PARENT)
        val tree = FamilyTree(owner)
        assertEquals(FamilyActionResult.NOT_IN_TREE, tree.addFamilyTreeAdmin(parent, sessionFor(owner)))
    }
}

class PasswordAndIdentityTest {               // FIX 4 + 5

    @Test
    fun `password hash verifies the right password only`() {
        val hash = PasswordHasher.hash("correct horse".toCharArray())
        assertFalse(hash.contains("correct horse"))
        assertTrue(PasswordHasher.verify("correct horse".toCharArray(), hash))
        assertFalse(PasswordHasher.verify("wrong".toCharArray(), hash))
        assertFalse(PasswordHasher.verify("correct horse".toCharArray(), "garbage"))
    }

    @Test
    fun `same password gives a different hash each time (salt)`() {
        assertNotEquals(PasswordHasher.hash("abc".toCharArray()), PasswordHasher.hash("abc".toCharArray()))
    }

    @Test
    fun `two objects with the same ID count as the same user`() {
        val owner = makeUser(70, UserRole.CHILD)
        val adminLoadedEarlier = makeUser(71, UserRole.PARENT)
        val adminLoadedNow = makeUser(71, UserRole.PARENT)   // same person, new object (like a fresh DB load)
        val tree = FamilyTree(owner, family_tree_administrator_par = listOf(adminLoadedEarlier))

        assertEquals(adminLoadedEarlier, adminLoadedNow)
        assertTrue(tree.canManageFamily(adminLoadedNow.user_ID))
    }

    @Test
    fun `unknown token gives no session`() {
        assertNull(SessionStore.findSession("not-a-real-token"))
    }
}
