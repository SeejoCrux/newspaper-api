package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestampWithTimeZone

/**
 * Registered users, identified by their Google account.
 */
object Users : Table("users") {
    val id          = uuid("id").clientDefault { java.util.UUID.randomUUID() }
    val googleId    = varchar("google_id", 255).uniqueIndex()
    val email       = varchar("email", 320).uniqueIndex()
    val displayName = varchar("display_name", 255)
    val avatarUrl   = varchar("avatar_url", 2048).nullable()
    val createdAt   = timestampWithTimeZone("created_at")
    val updatedAt   = timestampWithTimeZone("updated_at")

    override val primaryKey = PrimaryKey(id)
}
