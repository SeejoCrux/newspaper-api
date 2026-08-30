package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestampWithTimeZone

/**
 * Tracks every user who submitted a URL that already existed as a Scoop.
 * Points to the canonical Scoop so reviewers can see the full list of submitters.
 */
object ScoopLinkSubmitters : Table("scoop_link_submitters") {
    val scoopId     = uuid("scoop_id").references(Scoops.id)
    val userId      = uuid("user_id").references(Users.id)
    val submittedAt = timestampWithTimeZone("submitted_at")

    override val primaryKey = PrimaryKey(scoopId, userId)
}
