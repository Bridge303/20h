package Classes
import Functions.*
import Security.Session

data class ParentData(
            val user_owner_of_data : User,
            var family_trees : MutableList<FamilyTree> = mutableListOf(),
            var list_admin_trees : MutableList<FamilyTree> = mutableListOf()
            )
{
    // FIX 2: the acting user now comes from the Session (login token), and must be the owner of this ParentData
    fun addFamilyTreeAdminParent(user : User, familytree : FamilyTree, session : Session) : FamilyActionResult {
        if (session.user_ID != user_owner_of_data.user_ID) {
            println("You can only act from your own account!")
            return FamilyActionResult.UNAUTHORIZED
        }
        val result = familytree.addFamilyTreeAdmin(user, session)
        when (result) {
            FamilyActionResult.SUCCESS -> {
                println("Admin successfully added!")
            }

            FamilyActionResult.UNAUTHORIZED -> {
                println("You don't have permission!")
            }

            FamilyActionResult.USER_NOT_PARENT -> {
                println("This user is not a Parent!")
            }

            FamilyActionResult.ALREADY_EXISTS -> {
                println("This user is already an Admin of the family!")
            }

            FamilyActionResult.NOT_IN_TREE -> {
                println("This user has to accept an invite to the family first!")
            }

            else -> println("Adding Admin did not get through: $result")
        }
        return result
    }


    // FIX 3: accepting is done by the invited person themselves, with their own session
    fun acceptInviteToFamilyTree(given_familytree : FamilyTree, session : Session) : Boolean {  // Accepting an invite from a Child/Administrator of FamilyTree to join
        if (session.user_ID != user_owner_of_data.user_ID) return false
        val result = given_familytree.acceptInvite(session)
        if (result == FamilyActionResult.SUCCESS) {
            family_trees.add(given_familytree)
            if (given_familytree.isAdministrator(user_owner_of_data.user_ID)) list_admin_trees.add(given_familytree)
            return true
        }
        return false
    }
    fun inviteChildToTreeIfAdministrator(given_familytree : FamilyTree, child_to_be_invited : User, session : Session) : FamilyActionResult {    // invite a child to the tree if the parent is adminsitrator of the tree
        if (session.user_ID != user_owner_of_data.user_ID) return FamilyActionResult.UNAUTHORIZED
        // inviteToFamily itself checks that this parent is an admin and that the invited user is a CHILD
        return given_familytree.inviteToFamily(child_to_be_invited, FamilyInviteRole.EXTRA_CHILD, session)
    }
}
