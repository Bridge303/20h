package Classes

import Security.Session
import java.time.Instant

enum class FamilyActionResult {
    SUCCESS,
    UNAUTHORIZED,
    USER_NOT_CHILD,
    USER_NOT_PARENT,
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
    family_extra_childs_par: List<User> = emptyList(),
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
    private val extra_childs: MutableList<User> = family_extra_childs_par.toMutableList()
    private val pending_invites_list: MutableList<FamilyInvite> = mutableListOf()

    // Read-only copies for everyone else. Changing these copies does nothing to the family.
    val family_tree_administrator: List<User> get() = administrators.toList()
    val family_tree_members: List<User> get() = members.toList()
    val family_extra_childs: List<User> get() = extra_childs.toList()
    val pending_invites: List<FamilyInvite> get() = pending_invites_list.toList()

    // ALL users in a FamilyTree
    val all_family_users: List<User>
        get() = listOf(family_first_child) + extra_childs + administrators + members

    init {  println("Your FamilyTree : $family_tree_name has been made ")   }


    /// RIGHTS CHECKS
    // FIX 5: always compare by user_ID. Once users come from the database, the same person
    // can be two different objects in memory, so `user in list` on objects is not reliable.

    fun isOwner(user_ID: Int): Boolean = family_first_child.user_ID == user_ID

    fun isAdministrator(user_ID: Int): Boolean = administrators.any { it.user_ID == user_ID }

    // Owner (first child) or an admin may invite people and manage the family
    fun canManageFamily(user_ID: Int): Boolean = isOwner(user_ID) || isAdministrator(user_ID)

    fun isInTree(user_ID: Int): Boolean = all_family_users.any { it.user_ID == user_ID }

    // Use this check before EVERY location request: only people in the family may see locations
    fun canSeeLocations(viewer_ID: Int): Boolean = isInTree(viewer_ID)


    /// INVITES (FIX 3: nobody is added without accepting)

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
        val roleCheck = checkRoleAllowed(invited_person, role)
        if (roleCheck != FamilyActionResult.SUCCESS) return roleCheck

        pending_invites_list.add(FamilyInvite(invited_person, role, actor.user_ID))
        println("${invited_person.name} has been invited to your FamilyTree : $family_tree_name")
        return FamilyActionResult.SUCCESS
    }

    // Step 2: ONLY the invited person can accept, using their own session.
    fun acceptInvite(actor: Session): FamilyActionResult {
        val invite = pending_invites_list.find { it.invited_person.user_ID == actor.user_ID }   // returns the invite into val invite
            ?: return FamilyActionResult.NO_PENDING_INVITE  // if no invite is found / null return NOPENDINGINVITE

        // Check the role again: it may have changed since the invite was sent
        val roleCheck = checkRoleAllowed(invite.invited_person, invite.role)
        if (roleCheck != FamilyActionResult.SUCCESS) return roleCheck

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
    fun addFamilyTreeAdmin(user: User, actor: Session): FamilyActionResult {
        if (!canManageFamily(actor.user_ID)) {
            println("You are not an Administrator of the Family, so you dont have the capability of adding an Admin.")
            return FamilyActionResult.UNAUTHORIZED
        }
        if (user.user_role != UserRole.PARENT) {
            println("The user that you are trying to add : ${user.name} does not have the Parent role so can't be an Admin.")
            return FamilyActionResult.USER_NOT_PARENT
        }
        if (isAdministrator(user.user_ID)) {
            println("The user : ${user.name} is already an Admin in your FamilyTree : ${this.family_tree_name}.")
            return FamilyActionResult.ALREADY_EXISTS
        }
        if (members.none { it.user_ID == user.user_ID }) {
            println("The user : ${user.name} has to accept an invite to the family first.")
            return FamilyActionResult.NOT_IN_TREE
        }
        members.removeAll { it.user_ID == user.user_ID }
        administrators.add(user)
        println("${user.name} is now an Admin of your FamilyTree : ${this.family_tree_name}")
        return FamilyActionResult.SUCCESS
    }

    private fun checkRoleAllowed(user: User, role: FamilyInviteRole): FamilyActionResult = when (role) {
        FamilyInviteRole.ADMIN ->
            if (user.user_role == UserRole.PARENT) FamilyActionResult.SUCCESS else FamilyActionResult.USER_NOT_PARENT
        FamilyInviteRole.EXTRA_CHILD ->
            if (user.user_role == UserRole.CHILD) FamilyActionResult.SUCCESS else FamilyActionResult.USER_NOT_CHILD
        FamilyInviteRole.MEMBER -> FamilyActionResult.SUCCESS
    }


    // Getters Made Into STRING OUTPUTS

    fun getFamilyTreeChilds(): String
    {
        return "Care Receiver: " + extra_childs.joinToString(" ") { it.name }
    }

    fun getFamilyTreeAdministrators(): String
    {
        return "Administrators: " + administrators.joinToString(" ") { it.name }
    }

    fun getFamilyTreeMembers(): String
    {
        return "Members: " + members.joinToString(" ") { it.name }
    }

    fun getFamilyTreeFirstChild(): User
    {
        return this.family_first_child
    }

    /// TO_CHANGE FUNCTIONS FROM CHILDCLASS


    //Make a User which is in the Family Tree Members list an Administrator of that Family Tree
    fun makeUserAdministrator(userID_Of_Inviter : Int,UserID_Of_Invited : Int, session : Session) : FamilyActionResult {
        if (session.user_ID != user_owner_of_data.user_ID) return FamilyActionResult.UNAUTHORIZED
        val member = family_tree.family_tree_members.find { it.user_ID == userID } ?: return FamilyActionResult.NOT_IN_TREE
        return family_tree.addFamilyTreeAdmin(member, session)
    }

    // // Basic invite of somebody regardless Child or Parent to the Family Tree Member lists which means they have no Administrator rights
    // // FIX 1 + 2 + 3: sends an INVITE (the person joins only after accepting) and the acting user comes from the Session.
    // // The rights check (owner or admin) happens inside FamilyTree.inviteToFamily, so it can't be skipped.
    // fun inviteMemberToFamilyTree(userID : Int, family_tree : FamilyTree, session : Session) : FamilyActionResult {
    //     if (session.user_ID != user_owner_of_data.user_ID) {
    //         println("You can only act from your own account.")
    //         return FamilyActionResult.UNAUTHORIZED
    //     }
    //     val invited_person = searchForUserInDatabase(userID)
    //     val result = family_tree.inviteToFamily(invited_person, FamilyInviteRole.MEMBER, session)
    //     if (result == FamilyActionResult.SUCCESS) {
    //         println("The person ${invited_person.getUserUserName()} has been invited to familytree : ${family_tree.family_tree_name}")
    //     } else {
    //         println("Invite did not get through: $result")
    //     }
    //     return result
    // }
    
    /////   TO_CHANGE FUNCTIONS FROM ParentClass
}
