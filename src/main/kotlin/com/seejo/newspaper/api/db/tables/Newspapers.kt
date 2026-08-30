package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestampWithTimeZone
import java.util.UUID

object Newspapers : Table("newspapers") {
    val id              = uuid("id").clientDefault { UUID.randomUUID() }
    val printId         = uuid("print_id").references(Prints.id)
    val issueNumber     = integer("issue_number").uniqueIndex("idx_newspapers_issue_number")
    val headline        = varchar("headline", 255)
    val message         = varchar("message", 100)
    val archiveRule     = varchar("archive_rule", 30)
    val pdfStoragePath  = varchar("pdf_storage_path", 1024)
    val createdAt       = timestampWithTimeZone("created_at")
    val deletedAt       = timestampWithTimeZone("deleted_at").nullable()
    val deletedByUserId = uuid("deleted_by_user_id").references(Users.id).nullable()
    val deletionReason  = text("deletion_reason").nullable()

    override val primaryKey = PrimaryKey(id)
}
