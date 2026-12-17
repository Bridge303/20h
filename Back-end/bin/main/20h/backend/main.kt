import Classes.*
import Functions.*
import Security.PasswordHasher


fun main ()
{
    println("Backend Started Succesfully!")
     val user1 = User(
        "Name1",
        "username1",
        PasswordHasher.hash("124azeza".toCharArray()),
        "emailofUserOne",
        "+32412521523",
        321312,
        UserRole.CHILD
    )
    val user2 = User(
        "Name2",
        "username2",
        PasswordHasher.hash("124azeza".toCharArray()),
        "emailofUserOne",
        "+32412521523",
        321313,
        UserRole.CHILD
    )
    user1.changeUserRole(UserRole.CHILD) // has to be here otherwise no role so cant be child and has NuLL as userRole
    user2.changeUserRole(UserRole.CHILD) // might fix problem with no error with user2 childata check
    var userfamilytree1 = FamilyTree(
        family_first_child = user1,
        family_extra_childs_par = mutableListOf(),
        family_tree_administrator_par = mutableListOf(),
        family_tree_members_par = mutableListOf(),
        family_tree_name = "noname" 
    )
    val location1 = Location(3.0,3.32,9.2)
    var user1E = user1.getUserInfo()
    println(user1E)
    var location1E = location1.getLocationData()
    println(location1E)
    
}