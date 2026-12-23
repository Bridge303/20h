package Classes
import Functions.*
import Security.Session
import java.time.Instant

enum class FamilyActionResult {
    SUCCESS,
    UNAUTHORIZED,
    //
    //
    ALREADY_EXISTS,
    INVITE_ALREADY_PENDING,
    NO_PENDING_INVITE,
    NOT_IN_TREE
}

// Which place in the family an invited person gets once they ACCEPT
enum class FamilyInviteRole {
    MEMBER,         // can see the family (and locations), no admin rights
    ADMIN,          // must be a PARENT
    EXTRA_CHILD     // must be a CHILD (care receiver)
}

data class FamilyInvite(
    val invited_person: User,
    val role: FamilyInviteRole,
    val invited_by_ID: Int,
    val invited_at: Instant = Instant.now()
)

class FamilyTree(
    val family_first_child: User,
    family_tree_administrator_par: List<User> = emptyList(),
    family_tree_members_par: List<User> = emptyList(),
    var family_tree_name: String = "Family Tree 1",    // Need to verify before making family tree name in frontend
    val family_tree_ID: Int = 24      // still need to work on familytree identifiers
)
{
    // FIX 1: The real lists are PRIVATE and only changed by the functions below (which check rights).
    // `private set` on a MutableList was not enough: it only blocked replacing the list, not `.add()`.
    // We also COPY the lists given to the constructor, so the caller can't keep a reference and edit them later.
    private val administrators: MutableList<User> = family_tree_administrator_par.toMutableList()
    private val members: MutableList<User> = family_tree_members_par.toMutableList()
    private val pending_invites_list: MutableList<FamilyInvite> = mutableListOf()

    // Read-only copies for everyone else. Changing these copies does nothing to the family.
    val family_tree_administrator: List<User> get() = administrators.toList()
    val family_tree_members: List<User> get() = members.toList()
    val family_extra_childs: List<User> get() = extra_childs.toList()
    val pending_invites: List<FamilyInvite> get() = pending_invites_list.toList()

    // Getters Made Into STRING OUTPUTS

    fun getFamilyTreeAdministrators(): String { return "Administrators: " + administrators.joinToString(" ") { it.name } }
    
    fun getFamilyTreeMembers(): String { return "Members: " + members.joinToString(" ") { it.name } }

    // ALL users in a FamilyTree
    val all_family_users: List<User>
        get() = listOf(family_first_child) + extra_childs + administrators + members

    init {  println("Your FamilyTree : $family_tree_name has been made ")   }


    /// RIGHTS CHECKS
    // always compare by user_ID. Once users come from the database, the same person
    // can be two different objects in memory, so `user in list` on objects is not reliable.

    fun isOwner(user_ID: Int): Boolean = family_first_child.user_ID == user_ID

    fun isAdministrator(user_ID: Int): Boolean = administrators.any { it.user_ID == user_ID }

    // Owner (first child) or an admin may invite people and manage the family
    fun canManageFamily(user_ID: Int): Boolean = isOwner(user_ID) || isAdministrator(user_ID)

    fun isInTree(user_ID: Int): Boolean = all_family_users.any { it.user_ID == user_ID }

    // Use this check before EVERY location request: only people in the family may see locations
    fun canSeeLocations(viewer_ID: Int): Boolean = isInTree(viewer_ID)


    /// INVITES ( nobody is added without accepting )

    // no more adding straight into the member list.
    // This sends an INVITE; the person only joins after they accept with their own session.
    fun inviteMemberToFamilyTree(userID : Int, session : Session) : FamilyActionResult {
        if (!canManageFamily(session.user_ID)) return FamilyActionResult.UNAUTHORIZED
        val invited_person = searchForUserInDatabase(userID) ?: return FamilyActionResult.USER_NOT_FOUND
        return inviteToFamily(invited_person, FamilyInviteRole.MEMBER, session)
    }
    // Step 1: an owner/admin invites someone. They are NOT in the family yet.
    fun inviteToFamily(invited_person: User, role: FamilyInviteRole, actor: Session): FamilyActionResult {
        if (!canManageFamily(actor.user_ID)) {
            println("You are not an Administrator of the Family, so you dont have the capability of inviting somebody.")
            return FamilyActionResult.UNAUTHORIZED
        }
        if (isInTree(invited_person.user_ID)) return FamilyActionResult.ALREADY_EXISTS
        if (pending_invites_list.any { it.invited_person.user_ID == invited_person.user_ID }) {
            return FamilyActionResult.INVITE_ALREADY_PENDING
        }
        
        pending_invites_list.add(FamilyInvite(invited_person, role, actor.user_ID))
        println("${invited_person.name} has been invited to your FamilyTree : $family_tree_name")
        return FamilyActionResult.SUCCESS
    }

    // Step 2: ONLY the invited person can accept, using their own session.
    fun acceptInvite(actor: Session): FamilyActionResult {
        val invite = pending_invites_list.find { it.invited_person.user_ID == actor.user_ID }   // returns the invite into val invite
            ?: return FamilyActionResult.NO_PENDING_INVITE  // if no invite is found / null return NOPENDINGINVITE

        pending_invites_list.remove(invite)
        when (invite.role) {
            FamilyInviteRole.MEMBER -> members.add(invite.invited_person)
            FamilyInviteRole.ADMIN -> administrators.add(invite.invited_person)
            FamilyInviteRole.EXTRA_CHILD -> extra_childs.add(invite.invited_person)
        }
        println("${invite.invited_person.name} has joined your FamilyTree : $family_tree_name")
        return FamilyActionResult.SUCCESS
    }

    // The invited person says no
    fun declineInvite(actor: Session): FamilyActionResult {
        val removed = pending_invites_list.removeIf { it.invited_person.user_ID == actor.user_ID }
        return if (removed) FamilyActionResult.SUCCESS else FamilyActionResult.NO_PENDING_INVITE
    }

    // An owner/admin takes back an invite that hasn't been accepted yet
    fun cancelInvite(invited_person_ID: Int, actor: Session): FamilyActionResult {
        if (!canManageFamily(actor.user_ID)) return FamilyActionResult.UNAUTHORIZED
        val removed = pending_invites_list.removeIf { it.invited_person.user_ID == invited_person_ID }
        return if (removed) FamilyActionResult.SUCCESS else FamilyActionResult.NO_PENDING_INVITE
    }

    /// ADMIN RIGHTS

    // Make an EXISTING member (who already accepted) an admin.
    // To add someone new as admin, use inviteToFamily(..., FamilyInviteRole.ADMIN, ...).
    fun makeUserAdministrator(userID_Of_Member : Int, session : Session) : FamilyActionResult {
        if (!canManageFamily(session.user_ID)) return FamilyActionResult.UNAUTHORIZED
        if (isAdministrator(userID_Of_Member)) return FamilyActionResult.ALREADY_EXISTS
        val member = members.find { it.user_ID == userID_Of_Member } ?: return FamilyActionResult.NOT_IN_TREE

        members.remove(member)
        administrators.add(member)
        println("${member.name} is now an Admin of your FamilyTree : $family_tree_name")
        return FamilyActionResult.SUCCESS
    }
}
