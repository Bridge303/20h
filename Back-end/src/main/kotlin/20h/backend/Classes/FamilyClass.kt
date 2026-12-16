package Classes

enum class FamilyActionResult {
    SUCCESS,
    UNAUTHORIZED,
    USER_NOT_CHILD,
    USER_NOT_PARENT,
    ALREADY_EXISTS
}

class FamilyTree(
                val family_first_child : User,
                var family_extra_childs_par : MutableList<User> = mutableListOf(),
                var family_tree_administrator_par : MutableList<User> = mutableListOf(),
                var family_tree_members_par : MutableList<User> = mutableListOf(),
                var family_tree_name : String = "Family Tree 1",    // Need to verify before making family tree name in frontend
                val family_tree_ID : Int = 24      // still need to work on familytree identifiers
                ) 
{
    /// PRIVATE SETTERS TO ENFORCE THE RULES OF ADJUSTING MUTABLE OBJECTS
    // Pivate Set Family Admins so not just anybody can modify only within the FamilyTree is it allowed
    var family_tree_administrator : MutableList<User> = family_tree_administrator_par
        private set 
 
    // Private Set Members so not just anybody can adjust ( For the sake that not everybody would be able to see location)
    var family_tree_members : MutableList<User> = family_tree_members_par
        private set

    // Private Set for Extra Childs so not anybody can adjust so they can be in the FamilyTree and see location of the User
    var family_extra_childs : MutableList<User> = family_extra_childs_par
        private set

    // Custom Getter to get ALL users in a FamilyTree
    var all_family_users : List<User> = mutableListOf()
        get() = listOf(this.family_first_child) + this.family_extra_childs + this.family_tree_administrator + this.family_tree_members


    init {  println("Your FamilyTree : $family_tree_name has been made ")   }

    // Function to change Private Set Admin list with running checks to ensure they have the right to do so
    // Returning FAMILYACTIONRESULT => for giving the caller of function CHILD/PARENT update on actions and so it can change their own DATA
    fun addFamilyTreeAdmin(user : User,adder : User) : FamilyActionResult {
        // Check Rights
        if (adder == this.family_first_child || adder in this.family_tree_administrator){ 
            // Check user is PARENT so he can be ADMIN
            if (user.user_role == UserRole.PARENT) {
                // Check that user isnt already in list
                if (user !in family_tree_administrator) {
                    family_tree_administrator.add(user) 
                    println("${user.name} has been added to your FamilyTree : ${this.family_tree_name}")
                    return FamilyActionResult.SUCCESS
                }
                else {
                    println("The user : ${user.name} is already an Admin in your FamilyTree : ${this.family_tree_name}.")
                    return FamilyActionResult.ALREADY_EXISTS
                }
            }
            else {
                println("The user that you are trying to add : ${user.name} does not have the Parent role so can't be an Admin.")
                return FamilyActionResult.USER_NOT_PARENT
            }
        }
        else {
            println("You are not an Administrator of the Family, so you dont have the capability of inviting somebody.")
            return FamilyActionResult.UNAUTHORIZED
        }
    }

    // Function to change Private Set Extra Child list with running checks to ensure they have the right to do so
    fun addFamilyExtraChild(user : User, adder : User) {
        //Check Rights
        if (adder == this.family_first_child || adder in this.family_tree_administrator) {        
            if (user.user_role == UserRole.CHILD) {
                this.family_extra_childs.add(user)
            }
            else {
                println("The user you are trying to invite is not a child so cant be invited as Extra Child.")
            }
        }
        else {
            println("You are not an Administrator of the Family, so you dont have the capability of inviting somebody.")
        }
    }

    // More Checks?
    fun addFamilyTreeMember(user : User,adder : User) {
         //Check Rights
        if (adder == this.family_first_child || adder in this.family_tree_administrator) {        
            this.family_tree_members.add(user)
        }
        else {
            println("You are not an Administrator of the Family, so you dont have the capability of inviting somebody.")
        }
    }



    // Getters Made Into STRING OUTPUTS
    
    fun getFamilyTreeChilds(): String 
    {
        var temp_extra_child_list = ""
        for (user in family_extra_childs) 
        {
            val name_of_child : String = user.name
            temp_extra_child_list += "$name_of_child "
        }
        return "Care Receiver: $temp_extra_child_list"  // Needs better name then "Patients"
    }

    fun getFamilyTreeAdministrators(): String 
    {
        var temp_extra_admin_list = ""
        for (user in family_tree_administrator) 
        {
            val name_of_admin: String = user.name
            temp_extra_admin_list += "$name_of_admin "
        }
        return "Administrators: $temp_extra_admin_list"  
    }

    fun getFamilyTreeMembers(): String 
    {
        var temp_extra_members_list = ""
        for (user in family_tree_members) 
        {
            val name_of_members: String = user.name
            temp_extra_members_list += "$name_of_members "
        }
        return "Members: $temp_extra_members_list"  
    }

    fun getFamilyTreeFirstChild(): User
    {
        val temp_family_first_child = this.family_first_child
        return temp_family_first_child 
    }
}

//ask Sam what mutable list function should do and then make the function.
