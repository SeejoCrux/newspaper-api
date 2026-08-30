package com.seejo.newspaper.api.services

import com.seejo.newspaper.api.db.DatabaseFactory.dbQuery
import com.seejo.newspaper.api.db.tables.*
import com.seejo.newspaper.api.domain.models.*
import com.seejo.newspaper.api.util.TagNormalizer
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.slf4j.LoggerFactory
import java.time.OffsetDateTime
import java.util.UUID

class PrintService(
    private val webScreenshotService: WebScreenshotService
) {
    private val log = LoggerFactory.getLogger(PrintService::class.java)

    /**
     * Creates a new Print draft instance based on ordered tag-count pairs.
     * Selects Top N approved scoops by like count (tie-broken by id ASC) + 1 random approved scoop per tag.
     */
    suspend fun createPrint(
        request: CreatePrintRequest,
        createdByUserId: String
    ): PrintResponse {
        val printId = UUID.randomUUID()
        val now = OffsetDateTime.now()
        val userId = UUID.fromString(createdByUserId)

        // We collect all selected scoop IDs in order to avoid repeating content across sections
        val selectedScoopIds = mutableSetOf<UUID>()
        var currentPageNumber = 2 // Page 1 is reserved for Cover & Table of Contents

        data class PageDraft(
            val sectionOrdinal: Int,
            val tagName: String,
            val scoopId: UUID?,
            val isRandom: Boolean,
            val title: String,
            val contentType: String,
            val contentPath: String?,
            val webLinkUrl: String?,
            var screenshotPath: String?,
            val credit: String?,
            val ownerInfo: String?
        )

        val sectionDrafts = mutableListOf<Pair<String, List<PageDraft>>>()

        // 1. Gather all candidates in a database transaction
        dbQuery {
            request.sections.forEachIndexed { index, pair ->
                val normalizedTag = TagNormalizer.normalize(pair.tag)
                if (normalizedTag.isBlank()) return@forEachIndexed

                // Find tag entity
                val tagRow = Tags.selectAll().where { Tags.name eq normalizedTag }.firstOrNull()
                if (tagRow == null) {
                    sectionDrafts.add(normalizedTag to emptyList())
                    return@forEachIndexed
                }
                val tagId = tagRow[Tags.id]

                // Query all approved scoops associated with this tag
                val approvedTaggedScoopIds = (ScoopTags innerJoin Scoops)
                    .select(ScoopTags.scoopId)
                    .where { (ScoopTags.tagId eq tagId) and (Scoops.status eq ScoopStatus.APPROVED.name) }
                    .map { it[ScoopTags.scoopId] }

                if (approvedTaggedScoopIds.isEmpty()) {
                    sectionDrafts.add(normalizedTag to emptyList())
                    return@forEachIndexed
                }

                // Get like counts for all approved scoops in this tag
                val likeCounts = ScoopLikes
                    .select(ScoopLikes.scoopId, ScoopLikes.scoopId.count())
                    .where { ScoopLikes.scoopId inList approvedTaggedScoopIds }
                    .groupBy(ScoopLikes.scoopId)
                    .associate { it[ScoopLikes.scoopId] to it[ScoopLikes.scoopId.count()] }

                // Fetch full scoop rows
                val scoopRows = Scoops.selectAll()
                    .where { Scoops.id inList approvedTaggedScoopIds }
                    .toList()
                    .sortedWith(
                        compareByDescending<ResultRow> { likeCounts[it[Scoops.id]] ?: 0L }
                            .thenBy { it[Scoops.id] }
                    )

                // Available unshown scoops for this tag
                val unshownScoops = scoopRows.filterNot { selectedScoopIds.contains(it[Scoops.id]) }

                // Select Top N
                val topScoops = unshownScoops.take(pair.count.coerceAtLeast(0))
                topScoops.forEach { selectedScoopIds.add(it[Scoops.id]) }

                // Remaining for the random wildcard page
                val remainingForRandom = unshownScoops.drop(topScoops.size)
                val randomScoop = if (remainingForRandom.isNotEmpty()) {
                    remainingForRandom.random().also { selectedScoopIds.add(it[Scoops.id]) }
                } else null

                val pages = mutableListOf<PageDraft>()

                fun mapRowToPageDraft(row: ResultRow, isRandom: Boolean): PageDraft {
                    val sid = row[Scoops.id]
                    val type = row[Scoops.type]
                    val desc = row[Scoops.description]
                    val credit = row[Scoops.credit]
                    val ownerType = row[Scoops.ownerType]
                    val ownerUid = row[Scoops.ownerUserId]
                    val ownerFid = row[Scoops.ownerFeedId]

                    val ownerInfo = if (ownerType == "USER" && ownerUid != null) {
                        Users.selectAll().where { Users.id eq ownerUid }.firstOrNull()?.get(Users.displayName)
                    } else if (ownerType == "FEED" && ownerFid != null) {
                        PublicFeeds.selectAll().where { PublicFeeds.id eq ownerFid }.firstOrNull()?.get(PublicFeeds.name)
                    } else null

                    val webUrl = if (type == "WEB_LINK") {
                        ScoopWebLinks.selectAll().where { ScoopWebLinks.scoopId eq sid }
                            .firstOrNull()?.get(ScoopWebLinks.originalUrl)
                    } else null

                    return PageDraft(
                        sectionOrdinal = index + 1,
                        tagName = normalizedTag,
                        scoopId = sid,
                        isRandom = isRandom,
                        title = desc,
                        contentType = type,
                        contentPath = row[Scoops.storagePath],
                        webLinkUrl = webUrl,
                        screenshotPath = null,
                        credit = credit,
                        ownerInfo = ownerInfo
                    )
                }

                topScoops.forEach { pages.add(mapRowToPageDraft(it, isRandom = false)) }
                randomScoop?.let { pages.add(mapRowToPageDraft(it, isRandom = true)) }

                sectionDrafts.add(normalizedTag to pages)
            }
        }

        // 2. Capture screenshots for WEB_LINK pages outside blocking DB query
        for ((_, pages) in sectionDrafts) {
            for (page in pages) {
                if (page.contentType == "WEB_LINK" && page.webLinkUrl != null) {
                    try {
                        val shot = webScreenshotService.captureScreenshot(page.webLinkUrl)
                        page.screenshotPath = shot.screenshotPath
                    } catch (e: Exception) {
                        log.warn("Screenshot capture failed for {}: {}", page.webLinkUrl, e.message)
                    }
                }
            }
        }

        // 3. Persist Print, PrintSections, and PrintPages
        dbQuery {
            Prints.insert {
                it[Prints.id] = printId
                it[Prints.createdAt] = now
                it[Prints.createdByUserId] = userId
                it[Prints.status] = "DRAFT"
            }

            sectionDrafts.forEachIndexed { secIdx, (tagName, pages) ->
                val sectionId = UUID.randomUUID()
                PrintSections.insert {
                    it[PrintSections.id] = sectionId
                    it[PrintSections.printId] = printId
                    it[PrintSections.tagName] = tagName
                    it[PrintSections.ordinal] = secIdx + 1
                }

                pages.forEach { page ->
                    PrintPages.insert {
                        it[PrintPages.id] = UUID.randomUUID()
                        it[PrintPages.printId] = printId
                        it[PrintPages.sectionId] = sectionId
                        it[PrintPages.pageNumber] = currentPageNumber++
                        it[PrintPages.scoopId] = page.scoopId
                        it[PrintPages.isRandom] = page.isRandom
                        it[PrintPages.title] = page.title
                        it[PrintPages.contentType] = page.contentType
                        it[PrintPages.contentPath] = page.contentPath
                        it[PrintPages.webLinkUrl] = page.webLinkUrl
                        it[PrintPages.screenshotPath] = page.screenshotPath
                        it[PrintPages.credit] = page.credit
                        it[PrintPages.ownerInfo] = page.ownerInfo
                    }
                }
            }
        }

        return getPrint(printId.toString()) ?: error("Failed to load created print $printId")
    }

    /**
     * Retrieves a Print by ID with full section and page details.
     */
    suspend fun getPrint(printId: String): PrintResponse? = dbQuery {
        val pid = runCatching { UUID.fromString(printId) }.getOrNull() ?: return@dbQuery null
        val printRow = Prints.selectAll().where { Prints.id eq pid }.firstOrNull()
            ?: return@dbQuery null

        val sections = PrintSections.selectAll()
            .where { PrintSections.printId eq pid }
            .orderBy(PrintSections.ordinal, SortOrder.ASC)
            .map { secRow ->
                val secId = secRow[PrintSections.id]
                val pages = PrintPages.selectAll()
                    .where { PrintPages.sectionId eq secId }
                    .orderBy(PrintPages.pageNumber, SortOrder.ASC)
                    .map { pageRow ->
                        PrintPageResponse(
                            id = pageRow[PrintPages.id].toString(),
                            pageNumber = pageRow[PrintPages.pageNumber],
                            scoopId = pageRow[PrintPages.scoopId]?.toString(),
                            isRandom = pageRow[PrintPages.isRandom],
                            title = pageRow[PrintPages.title],
                            contentType = pageRow[PrintPages.contentType],
                            credit = pageRow[PrintPages.credit],
                            ownerInfo = pageRow[PrintPages.ownerInfo],
                            webLinkUrl = pageRow[PrintPages.webLinkUrl],
                            contentPath = pageRow[PrintPages.contentPath],
                            screenshotPath = pageRow[PrintPages.screenshotPath]
                        )
                    }

                PrintSectionResponse(
                    id = secId.toString(),
                    tagName = secRow[PrintSections.tagName],
                    ordinal = secRow[PrintSections.ordinal],
                    pages = pages
                )
            }

        PrintResponse(
            id = pid.toString(),
            createdAt = printRow[Prints.createdAt].toString(),
            createdByUserId = printRow[Prints.createdByUserId]?.toString(),
            status = printRow[Prints.status],
            sections = sections
        )
    }

    /**
     * Lists all Prints.
     */
    suspend fun listPrints(page: Int = 0, pageSize: Int = 20): PrintListResponse = dbQuery {
        val total = Prints.selectAll().count().toInt()
        val prints = Prints.selectAll()
            .orderBy(Prints.createdAt, SortOrder.DESC)
            .limit(pageSize)
            .offset((page * pageSize).toLong())
            .map { pRow ->
                val pid = pRow[Prints.id]
                val secCount = PrintSections.selectAll().where { PrintSections.printId eq pid }.count().toInt()
                val pageCount = PrintPages.selectAll().where { PrintPages.printId eq pid }.count().toInt()
                PrintSummaryResponse(
                    id = pid.toString(),
                    createdAt = pRow[Prints.createdAt].toString(),
                    createdByUserId = pRow[Prints.createdByUserId]?.toString(),
                    status = pRow[Prints.status],
                    sectionCount = secCount,
                    pageCount = pageCount
                )
            }

        PrintListResponse(prints = prints, total = total)
    }

    /**
     * Discards an unreleased Print draft.
     */
    suspend fun discardPrint(printId: String): Boolean = dbQuery {
        val pid = runCatching { UUID.fromString(printId) }.getOrNull() ?: return@dbQuery false
        val row = Prints.selectAll().where { Prints.id eq pid }.firstOrNull() ?: return@dbQuery false
        if (row[Prints.status] == "PUBLISHED") return@dbQuery false

        Prints.deleteWhere { id eq pid } > 0
    }
}
