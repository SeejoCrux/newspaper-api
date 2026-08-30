package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestampWithTimeZone
import java.util.UUID

object Prints : Table("prints") {
    val id              = uuid("id").clientDefault { UUID.randomUUID() }
    val createdAt       = timestampWithTimeZone("created_at")
    val createdByUserId = uuid("created_by_user_id").references(Users.id).nullable()
    val status          = varchar("status", 20)

    override val primaryKey = PrimaryKey(id)
}

object PrintSections : Table("print_sections") {
    val id       = uuid("id").clientDefault { UUID.randomUUID() }
    val printId  = uuid("print_id").references(Prints.id)
    val tagName  = varchar("tag_name", 100)
    val ordinal  = integer("ordinal")

    override val primaryKey = PrimaryKey(id)
}

object PrintPages : Table("print_pages") {
    val id             = uuid("id").clientDefault { UUID.randomUUID() }
    val printId        = uuid("print_id").references(Prints.id)
    val sectionId      = uuid("section_id").references(PrintSections.id)
    val pageNumber     = integer("page_number")
    val scoopId        = uuid("scoop_id").references(Scoops.id).nullable()
    val isRandom       = bool("is_random")
    val title          = varchar("title", 255)
    val contentType    = varchar("content_type", 20)
    val contentPath    = varchar("content_path", 1024).nullable()
    val webLinkUrl     = varchar("web_link_url", 2048).nullable()
    val screenshotPath = varchar("screenshot_path", 1024).nullable()
    val credit         = text("credit").nullable()
    val ownerInfo      = varchar("owner_info", 255).nullable()

    override val primaryKey = PrimaryKey(id)
}
