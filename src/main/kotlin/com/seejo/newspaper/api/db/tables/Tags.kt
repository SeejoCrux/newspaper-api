package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestampWithTimeZone
import java.util.UUID

object Tags : Table("tags") {
    val id        = uuid("id").clientDefault { UUID.randomUUID() }
    val name      = varchar("name", 100).uniqueIndex("idx_tags_name")
    val createdAt = timestampWithTimeZone("created_at")

    override val primaryKey = PrimaryKey(id)
}
