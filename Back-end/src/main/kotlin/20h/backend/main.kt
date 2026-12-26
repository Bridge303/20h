import Classes.*
import Security.PasswordHasher
import Database.DatabaseConnection
import Repository.AccountRepository
import Repository.LinkRepository

// Makes an account with a new email every run, so you can run this as often as you want
fun makeTestAccount(name: String): Long = AccountRepository.create(
    name = name,
    email = "${name.lowercase()}${System.currentTimeMillis()}@example.com",
    phone = "+32400000000",
    passwordHash = PasswordHasher.hash("test1234".toCharArray())
)

// Runs something that SHOULD fail, and prints which error it gave
fun expectError(block: () -> Unit) {
    val error = runCatching(block).exceptionOrNull()
    println("   got: ${error?.let { it::class.simpleName } ?: "NO ERROR, this is wrong!"}")
}

fun main() {
    //requested by tests + initiation of database:

    println("Database reachable: ${DatabaseConnection.ping()}")

    val ben = makeTestAccount("Ben")
    val grandma = makeTestAccount("Grandma")
    val stranger = makeTestAccount("Stranger")

    println("1. expect Ben: ${AccountRepository.findById(ben)?.name}")

    LinkRepository.request(supervisorId = ben, supervisedId = grandma, requestedBy = ben)
    println("2. expect 0 supervisors: ${LinkRepository.findSupervisorsOf(grandma).size}")

    println("3. same link twice, expect SQLIntegrityConstraintViolationException")
    expectError { LinkRepository.request(ben, grandma, ben) }

    println("4. Ben supervises himself, expect IllegalArgumentException")
    expectError { LinkRepository.request(ben, ben, ben) }

    println("5. a stranger requests it for them, expect IllegalArgumentException")
    expectError { LinkRepository.request(grandma, ben, stranger) }

    LinkRepository.request(supervisorId = grandma, supervisedId = ben, requestedBy = grandma)
    println("6. other way around works")


    //accpeted by tests:

    println("7. Ben accepts his own request, expect false: ${LinkRepository.accept(ben, grandma, acceptedBy = ben)}")
    println("8. still 0 supervisors: ${LinkRepository.findSupervisorsOf(grandma).size}")
    println("9. grandma accepts, expect true: ${LinkRepository.accept(ben, grandma, acceptedBy = grandma)}")
    println("10. now 1 supervisor: ${LinkRepository.findSupervisorsOf(grandma).size}")
    println("11. grandma accepts again, expect false: ${LinkRepository.accept(ben, grandma, acceptedBy = grandma)}")


    //Can see location test:

    println("12. accepted, but location is off, expect false: ${LinkRepository.canSeeLocation(ben, grandma)}")


    //Set location sharing tests:

    println("7. Ben accepts his own request, expect false: ${LinkRepository.accept(ben, grandma, acceptedBy = ben)}")
    println("8. still 0 supervisors: ${LinkRepository.findSupervisorsOf(grandma).size}")
    println("9. grandma accepts, expect true: ${LinkRepository.accept(ben, grandma, acceptedBy = grandma)}")
    println("10. now 1 supervisor: ${LinkRepository.findSupervisorsOf(grandma).size}")
    println("11. grandma accepts again, expect false: ${LinkRepository.accept(ben, grandma, acceptedBy = grandma)}")

    println("12. location is off, expect false: ${LinkRepository.canSeeLocation(ben, grandma)}")
    println("13. grandma turns it on, expect true: ${LinkRepository.setLocationSharing(ben, grandma, changedBy = grandma, enabled = true)}")
    println("14. now expect true: ${LinkRepository.canSeeLocation(ben, grandma)}")
    println("15. other way around, expect false: ${LinkRepository.canSeeLocation(grandma, ben)}")

    println("16. Ben turns it on himself, expect IllegalArgumentException")
    expectError { LinkRepository.setLocationSharing(ben, grandma, changedBy = ben, enabled = true) }
}