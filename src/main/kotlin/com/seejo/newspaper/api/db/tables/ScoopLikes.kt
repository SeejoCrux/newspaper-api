package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestampWithTimeZone

/**
 * Tracks Likes granted by users to approved Scoops.
 * Composite primary key (scoop_id, user_id) guarantees idempotency.
 */
object ScoopLikes : Table("scoop_likes") {
    val scoopId   = uuid("scoop_id").references(Scoops.id)
    val userId    = uuid("user_id").references(Users.id)
    val createdAt = timestampWithTimeZone("created_at")

    override val primaryKey = PrimaryKey(scoopId, userId)
}
