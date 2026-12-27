import Classes.*
import Functions.*
import Database.DatabaseConnection

fun main() {
    //requested by tests + initiation of database:
    println("Database reachable: ${DatabaseConnection.ping()}")
}