package com.seejo.newspaper.api.services

import com.seejo.newspaper.api.config.AppConfig
import com.seejo.newspaper.api.db.DatabaseFactory.dbQuery
import com.seejo.newspaper.api.db.tables.Newspapers
import com.seejo.newspaper.api.db.tables.Prints
import com.seejo.newspaper.api.domain.models.*
import com.seejo.newspaper.api.util.FileStorage
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.slf4j.LoggerFactory
import java.time.OffsetDateTime
import java.util.UUID

class NewspaperService(
    private val printService: PrintService,
    private val glacialArchiveService: GlacialArchiveService
) {
    private val log = LoggerFactory.getLogger(NewspaperService::class.java)

    /**
     * Publishes a Print draft into a permanent Newspaper PDF document and executes the archive rule.
     */
    suspend fun publishNewspaper(
        printId: String,
        request: PublishNewspaperRequest,
        publishedByUserId: String
    ): NewspaperResponse {
        val pid = runCatching { UUID.fromString(printId) }.getOrNull()
            ?: error("Invalid printId: $printId")

        val print = printService.getPrint(printId)
            ?: error("Print $printId not found")

        if (print.status == "PUBLISHED") {
            error("Print $printId has already been published as a Newspaper")
        }

        val newspaperId = UUID.randomUUID()
        val now = OffsetDateTime.now()

        // 1. Calculate next sequential issue number
        val nextIssueNumber = dbQuery {
            (Newspapers.selectAll().count() + 1).toInt()
        }

        // 2. Generate PDF document
        val pdfBytes = PdfNewspaperGenerator.generatePdf(
            headline = request.headline,
            message = request.message,
            issueNumber = nextIssueNumber,
            print = print
        )

        // 3. Save PDF artifact to newspapers/
        val pdfRelPath = FileStorage.saveNewspaperPdf(pdfBytes)

        // 4. Persist Newspaper entity & mark Print as PUBLISHED
        dbQuery {
            Newspapers.insert {
                it[id] = newspaperId
                it[Newspapers.printId] = pid
                it[issueNumber] = nextIssueNumber
                it[headline] = request.headline
                it[message] = request.message
                it[archiveRule] = request.archiveRule.name
                it[pdfStoragePath] = pdfRelPath
                it[createdAt] = now
            }

            Prints.update({ Prints.id eq pid }) {
                it[status] = "PUBLISHED"
            }
        }

        // 5. Execute Archiving Step based on ArchiveRule
        when (request.archiveRule) {
            ArchiveRule.NO_ARCHIVE -> {
                log.info("Archive rule is NO_ARCHIVE — skipping archival for newspaper {}", newspaperId)
            }
            ArchiveRule.ARCHIVE_PUBLISHED_ONLY -> {
                val scoopIdsToArchive = print.sections
                    .flatMap { it.pages }
                    .mapNotNull { it.scoopId }
                    .mapNotNull { runCatching { UUID.fromString(it) }.getOrNull() }
                    .toSet()

                log.info("Archiving {} published scoops for newspaper {}", scoopIdsToArchive.size, newspaperId)
                glacialArchiveService.archiveScoops(scoopIdsToArchive, newspaperId)
            }
            ArchiveRule.ARCHIVE_PERIOD -> {
                log.info("Archive rule is ARCHIVE_PERIOD — archiving all existing content for newspaper {}", newspaperId)
                glacialArchiveService.archiveAllExistingContent(newspaperId)
            }
        }

        return getNewspaper(newspaperId.toString()) ?: error("Failed to load created newspaper $newspaperId")
    }

    /**
     * Retrieves Newspaper details by ID.
     */
    suspend fun getNewspaper(newspaperId: String): NewspaperResponse? = dbQuery {
        val nid = runCatching { UUID.fromString(newspaperId) }.getOrNull() ?: return@dbQuery null
        val row = Newspapers.selectAll().where { Newspapers.id eq nid }.firstOrNull()
            ?: return@dbQuery null

        val isDeleted = row[Newspapers.deletedAt] != null
        val downloadUrl = "${AppConfig.baseUrl}/newspapers/$nid/download"

        NewspaperResponse(
            id = row[Newspapers.id].toString(),
            printId = row[Newspapers.printId].toString(),
            issueNumber = row[Newspapers.issueNumber],
            headline = row[Newspapers.headline],
            message = row[Newspapers.message],
            archiveRule = row[Newspapers.archiveRule],
            createdAt = row[Newspapers.createdAt].toString(),
            downloadUrl = downloadUrl,
            isDeleted = isDeleted,
            deletedAt = row[Newspapers.deletedAt]?.toString(),
            deletionReason = row[Newspapers.deletionReason]
        )
    }

    /**
     * Lists all Newspapers, newest first.
     */
    suspend fun listNewspapers(page: Int = 0, pageSize: Int = 20): NewspaperListResponse = dbQuery {
        val total = Newspapers.selectAll().count().toInt()
        val list = Newspapers.selectAll()
            .orderBy(Newspapers.createdAt, SortOrder.DESC)
            .limit(pageSize)
            .offset((page * pageSize).toLong())
            .map { row ->
                val nid = row[Newspapers.id]
                val isDeleted = row[Newspapers.deletedAt] != null
                NewspaperResponse(
                    id = nid.toString(),
                    printId = row[Newspapers.printId].toString(),
                    issueNumber = row[Newspapers.issueNumber],
                    headline = row[Newspapers.headline],
                    message = row[Newspapers.message],
                    archiveRule = row[Newspapers.archiveRule],
                    createdAt = row[Newspapers.createdAt].toString(),
                    downloadUrl = "${AppConfig.baseUrl}/newspapers/$nid/download",
                    isDeleted = isDeleted,
                    deletedAt = row[Newspapers.deletedAt]?.toString(),
                    deletionReason = row[Newspapers.deletionReason]
                )
            }

        NewspaperListResponse(newspapers = list, total = total)
    }

    /**
     * Soft-deletes a Newspaper with a required reason.
     */
    suspend fun deleteNewspaper(
        newspaperId: String,
        deletedByUserId: String,
        reason: String
    ): Boolean = dbQuery {
        val nid = runCatching { UUID.fromString(newspaperId) }.getOrNull() ?: return@dbQuery false
        val row = Newspapers.selectAll().where { Newspapers.id eq nid }.firstOrNull() ?: return@dbQuery false
        if (row[Newspapers.deletedAt] != null) return@dbQuery true // idempotent

        val uid = runCatching { UUID.fromString(deletedByUserId) }.getOrNull()
        val now = OffsetDateTime.now()

        Newspapers.update({ Newspapers.id eq nid }) {
            it[Newspapers.deletedAt] = now
            it[Newspapers.deletedByUserId] = uid
            it[Newspapers.deletionReason] = reason
        } > 0
    }

    /**
     * Returns the PDF relative path or deletion details for download handling.
     */
    suspend fun getDownloadInfo(newspaperId: String): DownloadInfo? = dbQuery {
        val nid = runCatching { UUID.fromString(newspaperId) }.getOrNull() ?: return@dbQuery null
        val row = Newspapers.selectAll().where { Newspapers.id eq nid }.firstOrNull() ?: return@dbQuery null

        DownloadInfo(
            pdfStoragePath = row[Newspapers.pdfStoragePath],
            issueNumber = row[Newspapers.issueNumber],
            isDeleted = row[Newspapers.deletedAt] != null,
            deletionReason = row[Newspapers.deletionReason],
            deletedAt = row[Newspapers.deletedAt]?.toString()
        )
    }

    data class DownloadInfo(
        val pdfStoragePath: String,
        val issueNumber: Int,
        val isDeleted: Boolean,
        val deletionReason: String?,
        val deletedAt: String?
    )
}
