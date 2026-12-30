import Functions.*
import Database.DatabaseConnection
import io.ktor.http.HttpStatusCode
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.routing
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import Security.SessionStore
import io.ktor.server.application.install
import io.ktor.server.response.respond
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive

fun main() {
    //requested by tests + initiation of database:
    println("Database reachable: ${DatabaseConnection.ping()}")
    embeddedServer(Netty, port = 8080, host = "127.0.0.1") { api() }.start(wait = true)
}

fun Application.api() {
    install(ContentNegotiation) { json() }
    routing {
        get("/hello") {
            call.respondText("Helo World!")
        }
        post("/locations") {
            val token = call.request.headers["Authorization"]?.removePrefix("Bearer ")
            val session = if (token == null) null else SessionStore.findSession(token)

            if (session == null) {
                call.respond(HttpStatusCode.Unauthorized)
                return@post
            }

            val location = call.receive<LocationRequest>()
            val saved = saveMyLocation(location.latitude, location.longitude, location.errorRadius, session)

            if (saved) {
                call.respond(HttpStatusCode.Created) //201
            } else {
                call.respond(HttpStatusCode.BadRequest) //400
            }
        }
    }
}