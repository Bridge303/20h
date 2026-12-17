package Classes
import Functions.*
import Security.Session



data class ChildData(
            val user_owner_of_data : User, 
            var emergency_contacts : MutableList<User> = mutableListOf(),
            var child_familys : MutableList<FamilyTree> = mutableListOf(),
            var other_child_family_trees : MutableList<FamilyTree> = mutableListOf(),
            var latest_locations_list : MutableList<Location> = mutableListOf()
            )
{

    init {child_familys.add(childMakeTreeInitialization(user_owner_of_data))} // Makes a familyTree for the child upon creation of Child(Object)
    
    fun getAllChildFamilys() : MutableList<FamilyTree> {
        return child_familys
    }
    
    fun getAllOtherChildFamilyTrees() : MutableList<FamilyTree> {
        return other_child_family_trees
    }

    fun getAllEmergencyContacts() : MutableList<User> {
        return emergency_contacts
    }
    // Basic invite of somebody regardless Child or Parent to the Family Tree Member lists which means they have no Administrator rights
    // FIX 1 + 2 + 3: sends an INVITE (the person joins only after accepting) and the acting user comes from the Session.
    // The rights check (owner or admin) happens inside FamilyTree.inviteToFamily, so it can't be skipped.
    fun inviteMemberToFamilyTree(userID : Int, family_tree : FamilyTree, session : Session) : FamilyActionResult {
        if (session.user_ID != user_owner_of_data.user_ID) {
            println("You can only act from your own account.")
            return FamilyActionResult.UNAUTHORIZED
        }
        val invited_person = searchForUserInDatabase(userID)
        val result = family_tree.inviteToFamily(invited_person, FamilyInviteRole.MEMBER, session)
        if (result == FamilyActionResult.SUCCESS) {
            println("The person ${invited_person.getUserUserName()} has been invited to familytree : ${family_tree.family_tree_name}")
        } else {
            println("Invite did not get through: $result")
        }
        return result
    }
    // Make a Parent which is in the Family Tree Members list a Administrator of that Family Tree
    fun makeParentAdministrator(userID : Int, family_tree : FamilyTree, session : Session) : FamilyActionResult {
        if (session.user_ID != user_owner_of_data.user_ID) return FamilyActionResult.UNAUTHORIZED
        val member = family_tree.family_tree_members.find { it.user_ID == userID } ?: return FamilyActionResult.NOT_IN_TREE
        return family_tree.addFamilyTreeAdmin(member, session)
    }
}