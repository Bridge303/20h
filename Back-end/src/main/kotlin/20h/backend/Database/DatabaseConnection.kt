package Database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.sql.Connection

// The ONLY place in the back-end that knows how to reach MySQL.
// `object` = exactly one exists, so the whole app shares one connection pool.
object DatabaseConnection {

    private val dataSource: HikariDataSource by lazy {      // created the first time it's used
        val config = HikariConfig().apply {
            jdbcUrl  = requireEnv("DB_URL")                  // e.g. jdbc:mysql://localhost:3306/twentyh
            username = requireEnv("DB_USER")
            password = requireEnv("DB_PASSWORD")
            maximumPoolSize = 5
            poolName = "20h-pool"
        }
        HikariDataSource(config)
    }

    // Borrow a connection, run `block`, ALWAYS give the connection back (even after an error).
    fun <T> withConnection(block: (Connection) -> T): T =
        dataSource.connection.use(block)

    // Quick check that MySQL is reachable and the login works.
    fun ping(): Boolean = withConnection { conn -> conn.isValid(2) }   // 2 = seconds to wait

    // Close the pool when the server shuts down.
    fun close() = dataSource.close()

    // Crash early with a clear message instead of a confusing JDBC error later.
    private fun requireEnv(name: String): String =
        System.getenv(name) ?: error("Environment variable $name is not set")
}