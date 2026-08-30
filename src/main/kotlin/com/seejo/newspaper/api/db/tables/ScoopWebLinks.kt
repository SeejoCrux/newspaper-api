package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table

/**
 * Stores the canonical URL for a WEB_LINK Scoop.
 * normalized_url is the deduplication key — a UNIQUE constraint prevents two Scoops
 * from being created for the same link.
 */
object ScoopWebLinks : Table("scoop_web_links") {
    val id            = uuid("id").clientDefault { java.util.UUID.randomUUID() }
    val scoopId       = uuid("scoop_id").references(Scoops.id).uniqueIndex()
    val normalizedUrl = varchar("normalized_url", 2048).uniqueIndex()
    val originalUrl   = varchar("original_url", 2048)

    override val primaryKey = PrimaryKey(id)
}
