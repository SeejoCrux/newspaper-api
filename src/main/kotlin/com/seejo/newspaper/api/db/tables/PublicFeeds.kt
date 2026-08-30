package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestampWithTimeZone

/**
 * Managed RSS/Atom feed sources. Super Admins and Reviewers can CRUD this table.
 * The poller reads it on every cycle to determine which feeds to fetch.
 */
object PublicFeeds : Table("public_feeds") {
    val id                    = uuid("id").clientDefault { java.util.UUID.randomUUID() }
    val name                  = varchar("name", 255)
    val url                   = varchar("url", 2048).uniqueIndex()
    val pollIntervalSeconds   = integer("poll_interval_seconds")
    val lastPolledAt          = timestampWithTimeZone("last_polled_at").nullable()
    val createdAt             = timestampWithTimeZone("created_at")
    val createdByUserId       = uuid("created_by_user_id").references(Users.id)

    override val primaryKey = PrimaryKey(id)
}
