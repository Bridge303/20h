import Classes.*
import kotlin.test.*

// Tests for how a family normally works: creating it, inviting, joining and admins.

class FamilyTreeCreationTest {

    @Test
    fun `new family only contains the owner`() {
        val owner = makeUser(1)
        val tree = FamilyTree(owner)

        assertTrue(tree.isOwner(owner.user_ID))
        assertTrue(tree.canManageFamily(owner.user_ID))
        assertEquals(listOf(owner), tree.all_family_users)
    }

    @Test
    fun `family without a given name gets the default name`() {
        assertEquals("Family Tree 1", FamilyTree(makeUser(1)).family_tree_name)
    }

    @Test
    fun `family keeps the given name`() {
        assertEquals("Oma", FamilyTree(makeUser(1), family_tree_name = "Oma").family_tree_name)
    }

    // The new system: everybody is just a User, the role depends on the family
    @Test
    fun `someone can be guarded in one family and be admin in another`() {
        val anna = makeUser(1)
        val ben = makeUser(2)
        val annasFamily = FamilyTree(anna, listOf(ben))
        val bensFamily = FamilyTree(ben, listOf(anna))

        assertTrue(annasFamily.isOwner(anna.user_ID))
        assertFalse(annasFamily.isAdministrator(anna.user_ID))
        assertTrue(bensFamily.isAdministrator(anna.user_ID))
        assertFalse(bensFamily.isOwner(anna.user_ID))
    }
}

class FamilyInviteTest {

    private val owner = makeUser(1)
    private val admin = makeUser(2)
    private val member = makeUser(3)
    private val friend = makeUser(4)
    private val tree = FamilyTree(owner, listOf(admin), listOf(member))

    @Test
    fun `invited person joins as member after accepting`() {
        assertEquals(FamilyActionResult.SUCCESS, tree.inviteToFamily(friend, FamilyInviteRole.MEMBER, sessionFor(owner)))
        assertFalse(tree.isInTree(friend.user_ID))

        assertEquals(FamilyActionResult.SUCCESS, tree.acceptInvite(sessionFor(friend)))
        assertTrue(friend in tree.family_tree_members)
        assertFalse(tree.isAdministrator(friend.user_ID))
        assertTrue(tree.pending_invites.isEmpty())
    }

    @Test
    fun `person invited as admin becomes admin after accepting`() {
        tree.inviteToFamily(friend, FamilyInviteRole.ADMIN, sessionFor(owner))
        assertFalse(tree.isAdministrator(friend.user_ID))

        tree.acceptInvite(sessionFor(friend))
        assertTrue(tree.isAdministrator(friend.user_ID))
    }

    @Test
    fun `admin can invite people too`() {
        assertEquals(FamilyActionResult.SUCCESS, tree.inviteToFamily(friend, FamilyInviteRole.MEMBER, sessionFor(admin)))
        assertEquals(admin.user_ID, tree.pending_invites.single().invited_by_ID)
    }

    @Test
    fun `person who declines does not join`() {
        tree.inviteToFamily(friend, FamilyInviteRole.MEMBER, sessionFor(owner))

        assertEquals(FamilyActionResult.SUCCESS, tree.declineInvite(sessionFor(friend)))
        assertEquals(FamilyActionResult.NO_PENDING_INVITE, tree.acceptInvite(sessionFor(friend)))
        assertFalse(tree.isInTree(friend.user_ID))
    }

    @Test
    fun `cancelled invite can not be accepted anymore`() {
        tree.inviteToFamily(friend, FamilyInviteRole.MEMBER, sessionFor(owner))

        assertEquals(FamilyActionResult.SUCCESS, tree.cancelInvite(friend.user_ID, sessionFor(admin)))
        assertEquals(FamilyActionResult.NO_PENDING_INVITE, tree.acceptInvite(sessionFor(friend)))
        assertFalse(tree.isInTree(friend.user_ID))
    }

    @Test
    fun `same person can not be invited twice`() {
        tree.inviteToFamily(friend, FamilyInviteRole.MEMBER, sessionFor(owner))
        assertEquals(FamilyActionResult.INVITE_ALREADY_PENDING, tree.inviteToFamily(friend, FamilyInviteRole.ADMIN, sessionFor(owner)))
        assertEquals(1, tree.pending_invites.size)
    }

    @Test
    fun `people already in the family can not be invited`() {
        for (person in listOf(owner, admin, member)) {
            assertEquals(FamilyActionResult.ALREADY_EXISTS, tree.inviteToFamily(person, FamilyInviteRole.MEMBER, sessionFor(owner)))
        }
    }
}

class FamilyAdminTest {

    private val owner = makeUser(1)
    private val admin = makeUser(2)
    private val member = makeUser(3)
    private val outsider = makeUser(4)
    private val tree = FamilyTree(owner, listOf(admin), listOf(member))

    @Test
    fun `owner can make a member admin`() {
        assertEquals(FamilyActionResult.SUCCESS, tree.makeUserAdministrator(member.user_ID, sessionFor(owner)))
        assertTrue(tree.isAdministrator(member.user_ID))
        // Moved from members to admins, so they are in the family only once
        assertFalse(member in tree.family_tree_members)
        assertEquals(1, tree.all_family_users.count { it == member })
    }

    @Test
    fun `admin can make a member admin`() {
        assertEquals(FamilyActionResult.SUCCESS, tree.makeUserAdministrator(member.user_ID, sessionFor(admin)))
        assertTrue(tree.isAdministrator(member.user_ID))
    }

    @Test
    fun `someone who is already admin gives ALREADY_EXISTS`() {
        assertEquals(FamilyActionResult.ALREADY_EXISTS, tree.makeUserAdministrator(admin.user_ID, sessionFor(owner)))
    }

    @Test
    fun `someone who has not joined can not become admin`() {
        assertEquals(FamilyActionResult.NOT_IN_TREE, tree.makeUserAdministrator(outsider.user_ID, sessionFor(owner)))

        // A pending invite is not enough either
        tree.inviteToFamily(outsider, FamilyInviteRole.MEMBER, sessionFor(owner))
        assertEquals(FamilyActionResult.NOT_IN_TREE, tree.makeUserAdministrator(outsider.user_ID, sessionFor(owner)))
        assertFalse(tree.isAdministrator(outsider.user_ID))
    }
}
