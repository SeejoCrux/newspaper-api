package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestampWithTimeZone
import java.util.UUID

object GlacialContents : Table("glacial_contents") {
    val id                    = uuid("id").clientDefault { UUID.randomUUID() }
    val originalScoopId       = uuid("original_scoop_id")
    val description           = text("description")
    val type                  = varchar("type", 20)
    val credit                = text("credit").nullable()
    val ownerType             = varchar("owner_type", 10)
    val ownerUserId           = uuid("owner_user_id").nullable()
    val ownerFeedId           = uuid("owner_feed_id").nullable()
    val compressedStoragePath = varchar("compressed_storage_path", 1024)
    val webLinkUrl            = varchar("web_link_url", 2048).nullable()
    val archivedAt            = timestampWithTimeZone("archived_at")
    val archivedByNewspaperId = uuid("archived_by_newspaper_id").references(Newspapers.id).nullable()

    override val primaryKey = PrimaryKey(id)
}
