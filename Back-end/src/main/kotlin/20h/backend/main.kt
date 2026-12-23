import Classes.*
import Functions.*
import Security.PasswordHasher
import Database.DatabaseConnection
import Repository.AccountRepository
import Repository.LocationRepository
import java.time.LocalDateTime
import java.time.ZoneOffset

fun main ()
{
    println("Database reachable: " + DatabaseConnection.ping())
    println(AccountRepository.findByEmail("nobody@test.com"))
    println("Backend Started Succesfully!")

    val newId = AccountRepository.create(
        name = "Test Child",
        email = "test.child@example.com",
        phone = "+32400000000",
        passwordHash = PasswordHasher.hash("test1234".toCharArray()),
        isChild = true
    )
    println("Created account with id $newId")
    println(AccountRepository.findById(newId))
    println(AccountRepository.findByEmail("test.child@example.com"))


    //TEST: location alert fun and location table connection to code
    val now = LocalDateTime.now(ZoneOffset.UTC)

    val id = AccountRepository.create(
        "Test Child",
        "test${System.currentTimeMillis()}@example.com",   // new email every run
        "+32400000000",
        PasswordHasher.hash("test1234".toCharArray()),
        true
    )

    println("1. expect NEVER_SENT: ${checkActivity(id)}")
    alertWhenNoActivityDetected(id)

    LocationRepository.create(id, 50.8, 4.5, null, now.minusHours(21))
    println("2. expect INACTIVE: ${checkActivity(id)}")
    alertWhenNoActivityDetected(id)

    LocationRepository.create(id, 50.8, 4.5, null, now)
    println("3. expect FINE: ${checkActivity(id)}")
    alertWhenNoActivityDetected(id)

    // Revamped Classes Testing 
}