package com.seejo.newspaper.api.services

import com.seejo.newspaper.api.db.DatabaseFactory.dbQuery
import com.seejo.newspaper.api.db.tables.*
import com.seejo.newspaper.api.domain.models.GlacialContentResponse
import com.seejo.newspaper.api.domain.models.GlacialListResponse
import com.seejo.newspaper.api.domain.models.ScoopStatus
import com.seejo.newspaper.api.domain.models.ThawResponse
import com.seejo.newspaper.api.util.FileStorage
import com.seejo.newspaper.api.util.UrlNormalizer
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.time.OffsetDateTime
import java.util.UUID

class GlacialArchiveService {

    private val log = LoggerFactory.getLogger(GlacialArchiveService::class.java)

    /**
     * Lists all archived glacial content items, newest first.
     */
    suspend fun listGlacialContent(page: Int = 0, pageSize: Int = 20): GlacialListResponse = dbQuery {
        val total = GlacialContents.selectAll().count().toInt()
        val rows = GlacialContents.selectAll()
            .orderBy(GlacialContents.archivedAt, SortOrder.DESC)
            .limit(pageSize)
            .offset((page * pageSize).toLong())
            .map {
                GlacialContentResponse(
                    id = it[GlacialContents.id].toString(),
                    originalScoopId = it[GlacialContents.originalScoopId].toString(),
                    description = it[GlacialContents.description],
                    type = it[GlacialContents.type],
                    credit = it[GlacialContents.credit],
                    ownerType = it[GlacialContents.ownerType],
                    ownerUserId = it[GlacialContents.ownerUserId]?.toString(),
                    ownerFeedId = it[GlacialContents.ownerFeedId]?.toString(),
                    webLinkUrl = it[GlacialContents.webLinkUrl],
                    compressedStoragePath = it[GlacialContents.compressedStoragePath],
                    archivedAt = it[GlacialContents.archivedAt].toString(),
                    archivedByNewspaperId = it[GlacialContents.archivedByNewspaperId]?.toString()
                )
            }

        GlacialListResponse(items = rows, total = total)
    }

    /**
     * Archives a specific set of scoops (used by ARCHIVE_PUBLISHED_ONLY).
     */
    suspend fun archiveScoops(scoopIds: Set<UUID>, newspaperId: UUID?) = dbQuery {
        if (scoopIds.isEmpty()) return@dbQuery
        val scoopsToArchive = Scoops.selectAll().where { Scoops.id inList scoopIds }.toList()
        scoopsToArchive.forEach { scoopRow ->
            archiveSingleScoop(scoopRow, newspaperId)
        }
    }

    /**
     * Archives all existing content in the database (used by ARCHIVE_PERIOD).
     */
    suspend fun archiveAllExistingContent(newspaperId: UUID?) = dbQuery {
        val allScoops = Scoops.selectAll().toList()
        allScoops.forEach { scoopRow ->
            archiveSingleScoop(scoopRow, newspaperId)
        }
    }

    private fun archiveSingleScoop(scoopRow: ResultRow, newspaperId: UUID?) {
        val sid = scoopRow[Scoops.id]
        val desc = scoopRow[Scoops.description]
        val type = scoopRow[Scoops.type]
        val credit = scoopRow[Scoops.credit]
        val ownerType = scoopRow[Scoops.ownerType]
        val ownerUserId = scoopRow[Scoops.ownerUserId]
        val ownerFeedId = scoopRow[Scoops.ownerFeedId]
        val rawPath = scoopRow[Scoops.storagePath]

        var webUrl: String? = null
        if (type == "WEB_LINK") {
            webUrl = ScoopWebLinks.selectAll().where { ScoopWebLinks.scoopId eq sid }
                .firstOrNull()?.get(ScoopWebLinks.originalUrl)
        }

        // Compress file content
        val rawBytes: ByteArray = if (rawPath != null) {
            val fileAbs = FileStorage.absolutePath(rawPath)
            if (Files.exists(fileAbs)) {
                FileStorage.readBytes(rawPath)
            } else {
                desc.toByteArray(Charsets.UTF_8)
            }
        } else {
            (webUrl ?: desc).toByteArray(Charsets.UTF_8)
        }

        val compressed = FileStorage.compressZstd(rawBytes)
        val extHint = rawPath?.substringAfterLast('.', "dat") ?: "txt"
        val glacialPath = FileStorage.saveGlacial("$sid.$extHint", compressed)

        // Insert into GlacialContents
        GlacialContents.insert {
            it[id] = UUID.randomUUID()
            it[originalScoopId] = sid
            it[description] = desc
            it[GlacialContents.type] = type
            it[GlacialContents.credit] = credit
            it[GlacialContents.ownerType] = ownerType
            it[GlacialContents.ownerUserId] = ownerUserId
            it[GlacialContents.ownerFeedId] = ownerFeedId
            it[compressedStoragePath] = glacialPath
            it[webLinkUrl] = webUrl
            it[archivedAt] = OffsetDateTime.now()
            it[archivedByNewspaperId] = newspaperId
        }

        // Purge likes, tags, submitters, web links, and the scoop itself
        ScoopLikes.deleteWhere { scoopId eq sid }
        ScoopTags.deleteWhere { scoopId eq sid }
        ScoopLinkSubmitters.deleteWhere { scoopId eq sid }
        ScoopWebLinks.deleteWhere { scoopId eq sid }
        Scoops.deleteWhere { id eq sid }

        // Remove uncompressed raw file from scoops/
        if (rawPath != null) {
            FileStorage.delete(rawPath)
        }

        log.info("Scoop {} archived into glacial storage ({})", sid, glacialPath)
    }

    /**
     * Thaws an item from glacial storage back into an active PENDING scoop.
     * Starts with zero likes and no tags, queued for moderation.
     */
    suspend fun thawContent(glacialId: UUID): ThawResponse? = dbQuery {
        val row = GlacialContents.selectAll().where { GlacialContents.id eq glacialId }.firstOrNull()
            ?: return@dbQuery null

        val compressedPath = row[GlacialContents.compressedStoragePath]
        val compressedBytes = FileStorage.readBytes(compressedPath)
        val decompressedBytes = FileStorage.decompressZstd(compressedBytes)

        val type = row[GlacialContents.type]
        val desc = row[GlacialContents.description]
        val credit = row[GlacialContents.credit]
        val ownerType = row[GlacialContents.ownerType]
        val ownerUserId = row[GlacialContents.ownerUserId]
        val ownerFeedId = row[GlacialContents.ownerFeedId]
        val webUrl = row[GlacialContents.webLinkUrl]

        val now = OffsetDateTime.now()
        val newScoopId = UUID.randomUUID()
        var newStoragePath: String? = null

        when (type) {
            "IMAGE" -> {
                newStoragePath = FileStorage.save("scoops/images", ".jpg", decompressedBytes.inputStream())
            }
            "REACTION" -> {
                val textContent = String(decompressedBytes, Charsets.UTF_8)
                newStoragePath = FileStorage.saveText(textContent)
            }
            "WEB_LINK" -> {
                newStoragePath = null
            }
        }

        // Insert into Scoops in PENDING state
        Scoops.insert {
            it[id] = newScoopId
            it[description] = desc
            it[Scoops.type] = type
            it[status] = ScoopStatus.PENDING.name
            it[Scoops.credit] = credit
            it[Scoops.ownerType] = ownerType
            it[Scoops.ownerUserId] = ownerUserId
            it[Scoops.ownerFeedId] = ownerFeedId
            it[storagePath] = newStoragePath
            it[createdAt] = now
            it[updatedAt] = now
        }

        if (type == "WEB_LINK" && webUrl != null) {
            val normUrl = UrlNormalizer.normalize(webUrl)
            ScoopWebLinks.insert {
                it[id] = UUID.randomUUID()
                it[scoopId] = newScoopId
                it[normalizedUrl] = normUrl
                it[originalUrl] = webUrl
            }
        }

        // Remove from GlacialContents and delete compressed .zst file
        GlacialContents.deleteWhere { id eq glacialId }
        FileStorage.delete(compressedPath)

        log.info("Glacial content {} thawed into new PENDING scoop {}", glacialId, newScoopId)
        ThawResponse(thawedScoopId = newScoopId.toString())
    }
}
