package Classes
import Functions.*

data class ParentData(
            val user_owner_of_data : User,
            var family_trees : MutableList<FamilyTree> = mutableListOf(),
            var list_admin_trees : MutableList<FamilyTree> = mutableListOf()
            )
{
    // ADDER HERE HAS TO STILL BE AUTHORIZED WITH TOKEN TO VERIFY ITS THE RIGHT PERSON AND NOT SOMEBODY PRETENDING
    fun addFamilyTreeAdminParent(user : User, familytree : FamilyTree){
        val adder = this.user_owner_of_data
        val result = familytree.addFamilyTreeAdmin(user, this.user_owner_of_data)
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
                println("This child is already in the family!")
            }
            else -> throw IllegalStateException("Adding Admin did not get through")
        }
    }


    fun acceptInviteToFamilyTree(given_familytree : FamilyTree) : Boolean{  // Accepting an invite from a Child/Administrator of FamilyTree to join
        var answer = false 

        return answer 
    }
    fun inviteChildToTreeIfAdministrator(given_familytree : FamilyTree,child_to_be_invited : User) {    // invite a child to the tree if the parent is adminsitrator of the tree
        
    }
    // fun inviteMemberToFamilyTree(userID : Int, family_tree : FamilyTree){    OUTDATED for the moment
    //     if (user_owner_of_data in family_tree.family_tree_administrator){
    //         var temp_user = searchForUserInDatabase(userID)   
    //         var temp_user_name = temp_user.getUserUserName()
    //         var temp_family_tree_name = family_tree.family_tree_name
    //         family_tree.family_tree_members.add(searchForUserInDatabase(userID),user_owner_of_data)

    //         println("The person $temp_user_name has been added to the members list of familytree : $temp_family_tree_name")
    //     } else{
    //         println("You do not have the rights to do these actions.")
    //     }
    // }
}
