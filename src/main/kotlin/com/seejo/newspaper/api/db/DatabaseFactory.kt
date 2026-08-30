package com.seejo.newspaper.api.db

import com.seejo.newspaper.api.config.AppConfig
import com.seejo.newspaper.api.db.tables.*
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory

/**
 * Bootstraps the database connection pool (HikariCP), runs Flyway migrations,
 * and connects Exposed to the pool.
 */
object DatabaseFactory {

    private val log = LoggerFactory.getLogger(DatabaseFactory::class.java)

    fun init() {
        val dataSource = buildDataSource()
        runMigrations(dataSource)
        Database.connect(dataSource)
        log.info("Database initialised successfully")
    }

    private fun buildDataSource(): HikariDataSource {
        val config = HikariConfig().apply {
            jdbcUrl = AppConfig.jdbcUrl
            username = AppConfig.pgUsername
            password = AppConfig.pgPassword
            driverClassName = "org.postgresql.Driver"
            maximumPoolSize = 10
            minimumIdle = 2
            idleTimeout = 600_000
            connectionTimeout = 30_000
            validationTimeout = 5_000
            isAutoCommit = false
            transactionIsolation = "TRANSACTION_READ_COMMITTED"
            poolName = "NewspaperHikariPool"
            addDataSourceProperty("reWriteBatchedInserts", "true")
        }
        return HikariDataSource(config)
    }

    private fun runMigrations(dataSource: HikariDataSource) {
        log.info("Running Flyway migrations…")
        Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .baselineOnMigrate(true)
            .load()
            .migrate()
        log.info("Flyway migrations complete")
    }

    /** Convenience wrapper — runs a DB block in a coroutine-friendly suspended transaction. */
    suspend fun <T> dbQuery(block: () -> T): T =
        kotlinx.coroutines.Dispatchers.IO.let { dispatcher ->
            kotlinx.coroutines.withContext(dispatcher) {
                transaction { block() }
            }
        }
}
