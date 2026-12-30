import Repository.LocationRepository
import Security.SessionStore
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlin.test.*

class LocationEndpointTest : LinkTestBase() {

    // Sends this JSON to POST /locations and checks the status code
    private fun check(expected: HttpStatusCode, token: String?, json: String) = testApplication {
        application { api() }
        val response = client.post("/locations") {
            if (token != null) header("Authorization", "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(json)
        }
        assertEquals(expected, response.status)
    }

    private fun grandmasToken() = SessionStore.createSession(grandma.toInt())
    private val brussels = """{"latitude": 50.8, "longitude": 4.4, "errorRadius": 20}"""

    @Test
    fun `a valid location is saved with the right values`() {
        check(HttpStatusCode.Created, grandmasToken(), brussels)

        val saved = LocationRepository.findByAccountId(grandma)
        assertNotNull(saved)
        assertEquals(50.8, saved.latitude)
        assertEquals(4.4, saved.longitude)
        assertEquals(20, saved.errorRadius)
    }

    @Test
    fun `a missing or fake token gets a 401 and saves nothing`() {
        check(HttpStatusCode.Unauthorized, null, brussels)
        check(HttpStatusCode.Unauthorized, "fake-token", brussels)
        assertNull(LocationRepository.findByAccountId(grandma))
    }

    @Test
    fun `an impossible or missing latitude gets a 400 and saves nothing`() {
        check(HttpStatusCode.BadRequest, grandmasToken(), """{"latitude": 95, "longitude": 4.4}""")
        check(HttpStatusCode.BadRequest, grandmasToken(), """{"longitude": 4.4}""")
        assertNull(LocationRepository.findByAccountId(grandma))
    }

    @Test
    fun `a location without a radius is saved`() {
        check(HttpStatusCode.Created, grandmasToken(), """{"latitude": 50.8, "longitude": 4.4}""")

        val saved = LocationRepository.findByAccountId(grandma)
        assertNotNull(saved)
        assertNull(saved.errorRadius)
    }

    @Test
    fun `an impossible longitude gets a 400 and saves nothing`() {
        check(HttpStatusCode.BadRequest, grandmasToken(), """{"latitude": 50.8, "longitude": 180.1}""")
        assertNull(LocationRepository.findByAccountId(grandma))
    }

    @Test
    fun `text that is not JSON gets a 400 and saves nothing`() {
        check(HttpStatusCode.BadRequest, grandmasToken(), "hello")
        assertNull(LocationRepository.findByAccountId(grandma))
    }
}