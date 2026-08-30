package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestampWithTimeZone

/**
 * Roles lookup table. Seeded by Flyway migration V8.
 * Possible names: READER, REVIEWER, SUPER_ADMIN
 */
object Roles : Table("roles") {
    val id   = integer("id").autoIncrement()
    val name = varchar("name", 50).uniqueIndex()

    override val primaryKey = PrimaryKey(id)
}
