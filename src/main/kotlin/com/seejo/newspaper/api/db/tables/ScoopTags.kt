package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestampWithTimeZone

object ScoopTags : Table("scoop_tags") {
    val scoopId   = uuid("scoop_id").references(Scoops.id)
    val tagId     = uuid("tag_id").references(Tags.id)
    val createdAt = timestampWithTimeZone("created_at")

    override val primaryKey = PrimaryKey(scoopId, tagId)
}
