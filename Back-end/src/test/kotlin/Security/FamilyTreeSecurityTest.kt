import Classes.*
import Security.PasswordHasher
import Security.Session
import Security.SessionStore
import java.time.Instant
import kotlin.test.*

// Tests for the security rules: who is NOT allowed to do something.
// Run with: .\gradlew test

class FamilyTreeListProtectionTest {

    @Test
    fun `changing the returned lists does not change the family`() {
        val tree = FamilyTree(
            makeUser(1),
            family_tree_administrator_par = listOf(makeUser(2), makeUser(3)),
            family_tree_members_par = listOf(makeUser(4), makeUser(5))
        )
        // Force the read-only lists back to mutable ones and add a stranger
        (tree.family_tree_members as MutableList<User>).add(makeUser(99))
        (tree.family_tree_administrator as MutableList<User>).add(makeUser(99))

        assertFalse(tree.isInTree(99))
        assertFalse(tree.isAdministrator(99))
    }

    @Test
    fun `lists passed to the constructor can not be edited afterwards`() {
        val startMembers = mutableListOf<User>()
        val startAdmins = mutableListOf<User>()
        val tree = FamilyTree(makeUser(1), startAdmins, startMembers)

        startMembers.add(makeUser(2))
        startAdmins.add(makeUser(3))

        assertFalse(tree.isInTree(2))
        assertFalse(tree.isInTree(3))
    }
}

class FamilyRightsTest {

    private val owner = makeUser(1)
    private val admin = makeUser(2)
    private val member = makeUser(3)
    private val outsider = makeUser(4)
    private val friend = makeUser(5)
    private val tree = FamilyTree(owner, listOf(admin), listOf(member))   // new for every test

    @Test
    fun `outsider can not invite people`() {
        assertEquals(FamilyActionResult.UNAUTHORIZED, tree.inviteToFamily(friend, FamilyInviteRole.MEMBER, sessionFor(outsider)))
        assertTrue(tree.pending_invites.isEmpty())
    }

    @Test
    fun `normal member can not invite people`() {
        assertEquals(FamilyActionResult.UNAUTHORIZED, tree.inviteToFamily(friend, FamilyInviteRole.MEMBER, sessionFor(member)))
        assertTrue(tree.pending_invites.isEmpty())
    }

    // The rights check comes before the database search, so this works without MySQL
    @Test
    fun `outsider can not invite by user ID`() {
        assertEquals(FamilyActionResult.UNAUTHORIZED, tree.inviteMemberToFamilyTree(friend.user_ID, sessionFor(outsider)))
    }

    @Test
    fun `normal member can not make themselves admin`() {
        assertEquals(FamilyActionResult.UNAUTHORIZED, tree.makeUserAdministrator(member.user_ID, sessionFor(member)))
        assertFalse(tree.isAdministrator(member.user_ID))
    }

    @Test
    fun `outsider can not make a member admin`() {
        assertEquals(FamilyActionResult.UNAUTHORIZED, tree.makeUserAdministrator(member.user_ID, sessionFor(outsider)))
        assertFalse(tree.isAdministrator(member.user_ID))
    }

    @Test
    fun `admin of another family has no rights here`() {
        FamilyTree(friend, listOf(outsider))      // outsider is admin, but of friend's family
        assertFalse(tree.canManageFamily(outsider.user_ID))
        assertEquals(FamilyActionResult.UNAUTHORIZED, tree.makeUserAdministrator(member.user_ID, sessionFor(outsider)))
    }

    @Test
    fun `normal member can not cancel an invite`() {
        tree.inviteToFamily(friend, FamilyInviteRole.MEMBER, sessionFor(owner))
        assertEquals(FamilyActionResult.UNAUTHORIZED, tree.cancelInvite(friend.user_ID, sessionFor(member)))
        assertEquals(1, tree.pending_invites.size)
    }

    @Test
    fun `someone else can not accept or decline an invite`() {
        tree.inviteToFamily(friend, FamilyInviteRole.MEMBER, sessionFor(owner))

        assertEquals(FamilyActionResult.NO_PENDING_INVITE, tree.acceptInvite(sessionFor(outsider)))
        assertEquals(FamilyActionResult.NO_PENDING_INVITE, tree.declineInvite(sessionFor(outsider)))
        assertFalse(tree.isInTree(outsider.user_ID))
        assertFalse(tree.isInTree(friend.user_ID))
        assertEquals(1, tree.pending_invites.size)
    }

    @Test
    fun `only people in the family can see locations`() {
        assertTrue(tree.canSeeLocations(owner.user_ID))
        assertTrue(tree.canSeeLocations(admin.user_ID))
        assertTrue(tree.canSeeLocations(member.user_ID))
        assertFalse(tree.canSeeLocations(outsider.user_ID))
    }

    @Test
    fun `invited person can not see locations until they accept`() {
        tree.inviteToFamily(friend, FamilyInviteRole.MEMBER, sessionFor(owner))
        assertFalse(tree.canSeeLocations(friend.user_ID))

        tree.acceptInvite(sessionFor(friend))
        assertTrue(tree.canSeeLocations(friend.user_ID))
    }
}

class PasswordAndSessionTest {

    @Test
    fun `password hash verifies the right password only`() {
        val hash = PasswordHasher.hash("correct horse".toCharArray())
        assertFalse(hash.contains("correct horse"))
        assertTrue(PasswordHasher.verify("correct horse".toCharArray(), hash))
        assertFalse(PasswordHasher.verify("wrong".toCharArray(), hash))
        assertFalse(PasswordHasher.verify("correct horse".toCharArray(), "garbage"))
    }

    @Test
    fun `same password gives a different hash each time`() {
        assertNotEquals(PasswordHasher.hash("abc".toCharArray()), PasswordHasher.hash("abc".toCharArray()))
    }

    @Test
    fun `token gives back the session of the right user`() {
        val token = SessionStore.createSession(700)
        assertEquals(700, SessionStore.findSession(token)?.user_ID)
    }

    @Test
    fun `unknown token gives no session`() {
        assertNull(SessionStore.findSession("not-a-real-token"))
    }

    @Test
    fun `token stops working after logout`() {
        val token = SessionStore.createSession(701)
        SessionStore.endSession(token)
        assertNull(SessionStore.findSession(token))
    }

    @Test
    fun `session expires after its end time`() {
        val now = Instant.now()
        assertTrue(Session(702, now.minusSeconds(1)).isExpired(now))
        assertFalse(Session(702, now.plusSeconds(60)).isExpired(now))
    }
}
