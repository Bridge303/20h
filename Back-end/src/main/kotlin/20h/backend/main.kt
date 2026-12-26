import Classes.*
import Functions.*
import Security.PasswordHasher
import Database.DatabaseConnection
import Repository.LocationRepository
import Repository.AccountRepository
import Repository.LinkRepository
import java.time.LocalDateTime
import java.time.ZoneOffset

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

    //

    val now = LocalDateTime.now(ZoneOffset.UTC)

    LocationRepository.create(grandma, 50.8, 4.5, null, now.minusHours(21))
    println("17. expect [$ben]: ${alertWhenNoActivityDetected(grandma)}")

    LocationRepository.create(grandma, 50.8, 4.5, null, now)
    println("18. grandma moved, expect []: ${alertWhenNoActivityDetected(grandma)}")

    LocationRepository.create(ben, 50.8, 4.5, null, now.minusHours(21))
    println("19. Ben never accepted grandma's request, expect []: ${alertWhenNoActivityDetected(ben)}")

    val mom = makeTestAccount("Mom")
    LinkRepository.request(mom, grandma, requestedBy = mom)
    LinkRepository.accept(mom, grandma, acceptedBy = grandma)
    println("20. mom picks 12 hours, expect true: ${LinkRepository.setInactivityThreshold(mom, grandma, changedBy = mom, hours = 12)}")

    val lucas = makeTestAccount("Lucas")
    LinkRepository.request(mom, lucas, requestedBy = mom)
    LinkRepository.accept(mom, lucas, acceptedBy = lucas)
    LinkRepository.setInactivityThreshold(mom, lucas, changedBy = mom, hours = 12)
    LinkRepository.request(ben, lucas, requestedBy = ben)
    LinkRepository.accept(ben, lucas, acceptedBy = lucas)

    LocationRepository.create(lucas, 50.8, 4.5, null, now.minusHours(15))
    println("21. 15 hours, expect only mom [$mom]: ${alertWhenNoActivityDetected(lucas)}")

    LocationRepository.create(lucas, 50.8, 4.5, null, now.minusHours(13))
    println("22. 13 hours, still only mom [$mom]: ${alertWhenNoActivityDetected(lucas)}")


    //setInactivityThreshold tests:

    println("23. grandma changes mom's hours, expect IllegalArgumentException")
    expectError { LinkRepository.setInactivityThreshold(mom, grandma, changedBy = grandma, hours = 48) }
}