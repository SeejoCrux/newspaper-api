package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestampWithTimeZone

/**
 * Central Scoops table. A Scoop is any piece of submitted news content awaiting moderation.
 *
 * owner_type  | owner_user_id | owner_feed_id | meaning
 * ------------|---------------|---------------|--------------------------------------------
 * USER        | UUID          | null          | submitted by a registered Reader
 * FEED        | null          | UUID          | ingested automatically from a public feed
 */
object Scoops : Table("scoops") {
    val id            = uuid("id").clientDefault { java.util.UUID.randomUUID() }
    val description   = text("description")
    /** IMAGE | WEB_LINK | REACTION */
    val type          = varchar("type", 20)
    /** PENDING | IN_REVIEW | APPROVED | REJECTED */
    val status        = varchar("status", 20).default("PENDING")
    val reviewerId    = uuid("reviewer_id").references(Users.id).nullable()
    val reviewedAt    = timestampWithTimeZone("reviewed_at").nullable()
    val reviewerNotes = text("reviewer_notes").nullable()
    /** Optional credit — may differ from the owner (e.g. original artist). Null for feed-ingested scoops. */
    val credit        = text("credit").nullable()
    /** USER | FEED */
    val ownerType     = varchar("owner_type", 10)
    val ownerUserId   = uuid("owner_user_id").references(Users.id).nullable()
    val ownerFeedId   = uuid("owner_feed_id").references(PublicFeeds.id).nullable()
    /**
     * For IMAGE and REACTION types: the path to the file on disk relative to PATH_STORAGE.
     * Null for WEB_LINK (link data lives in scoop_web_links).
     */
    val storagePath   = varchar("storage_path", 1024).nullable()
    val createdAt     = timestampWithTimeZone("created_at")
    val updatedAt     = timestampWithTimeZone("updated_at")

    override val primaryKey = PrimaryKey(id)
}
