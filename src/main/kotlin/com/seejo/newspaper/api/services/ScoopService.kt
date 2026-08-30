package com.seejo.newspaper.api.services

import com.seejo.newspaper.api.db.DatabaseFactory.dbQuery
import com.seejo.newspaper.api.db.tables.*
import com.seejo.newspaper.api.domain.models.*
import com.seejo.newspaper.api.util.FileStorage
import com.seejo.newspaper.api.util.UrlNormalizer
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.io.ByteArrayInputStream
import java.time.OffsetDateTime
import java.util.UUID

class ScoopService {

    // ─── Submit ───────────────────────────────────────────────────────────────

    suspend fun submitScoop(
        request: SubmitScoopRequest,
        submittingUserId: String
    ): ScoopResult = dbQuery {
        val type = runCatching { ScoopType.valueOf(request.type.uppercase()) }
            .getOrElse { return@dbQuery ScoopResult.InvalidType(request.type) }
        val now = OffsetDateTime.now()
        val userId = UUID.fromString(submittingUserId)
        when (type) {
            ScoopType.WEB_LINK -> submitWebLink(request, userId, now)
            ScoopType.REACTION -> submitReaction(request, userId, now)
            ScoopType.IMAGE    -> ScoopResult.Error("Use multipart POST /scoops/image for image uploads")
        }
    }

    suspend fun submitImageScoop(
        description: String,
        credit: String?,
        submittingUserId: String,
        fileName: String,
        bytes: ByteArray
    ): ScoopResult = dbQuery {
        val now = OffsetDateTime.now()
        val userId = UUID.fromString(submittingUserId)
        val extension = "." + (fileName.substringAfterLast('.', "bin"))
        val storagePath = FileStorage.save("images", extension, ByteArrayInputStream(bytes))
        val scoopId = UUID.randomUUID()
        Scoops.insert {
            it[Scoops.id]           = scoopId
            it[Scoops.description]  = description
            it[Scoops.type]         = ScoopType.IMAGE.name
            it[Scoops.status]       = ScoopStatus.PENDING.name
            it[Scoops.credit]       = credit
            it[Scoops.ownerType]    = OwnerType.USER.name
            it[Scoops.ownerUserId]  = userId
            it[Scoops.ownerFeedId]  = null
            it[Scoops.storagePath]  = storagePath
            it[Scoops.createdAt]    = now
            it[Scoops.updatedAt]    = now
        }
        ScoopResult.Created(scoopId.toString())
    }

    private fun submitWebLink(request: SubmitScoopRequest, userId: UUID, now: OffsetDateTime): ScoopResult {
        val normalizedUrl = UrlNormalizer.normalize(request.content)
        val existing = ScoopWebLinks.selectAll().where { ScoopWebLinks.normalizedUrl eq normalizedUrl }.firstOrNull()
        if (existing != null) {
            val existingScoopId = existing[ScoopWebLinks.scoopId]
            ScoopLinkSubmitters.insertIgnore {
                it[ScoopLinkSubmitters.scoopId]     = existingScoopId
                it[ScoopLinkSubmitters.userId]      = userId
                it[ScoopLinkSubmitters.submittedAt] = now
            }
            return ScoopResult.Duplicate(existingScoopId.toString())
        }
        val scoopId = UUID.randomUUID()
        Scoops.insert {
            it[id]              = scoopId
            it[description]     = request.description
            it[Scoops.credit]   = request.credit
            it[type]            = ScoopType.WEB_LINK.name
            it[status]          = ScoopStatus.PENDING.name
            it[ownerType]       = OwnerType.USER.name
            it[ownerUserId]     = userId
            it[ownerFeedId]     = null
            it[storagePath]     = null
            it[createdAt]       = now
            it[updatedAt]       = now
        }
        ScoopWebLinks.insert {
            it[ScoopWebLinks.id]            = UUID.randomUUID()
            it[ScoopWebLinks.scoopId]       = scoopId
            it[ScoopWebLinks.normalizedUrl] = normalizedUrl
            it[ScoopWebLinks.originalUrl]   = request.content
        }
        ScoopLinkSubmitters.insertIgnore {
            it[ScoopLinkSubmitters.scoopId]     = scoopId
            it[ScoopLinkSubmitters.userId]      = userId
            it[ScoopLinkSubmitters.submittedAt] = now
        }
        return ScoopResult.Created(scoopId.toString())
    }

    private fun submitReaction(request: SubmitScoopRequest, userId: UUID, now: OffsetDateTime): ScoopResult {
        val storagePath = FileStorage.saveText(request.content)
        val scoopId = UUID.randomUUID()
        Scoops.insert {
            it[Scoops.id]          = scoopId
            it[Scoops.description] = request.description
            it[Scoops.credit]      = request.credit
            it[Scoops.type]        = ScoopType.REACTION.name
            it[Scoops.status]      = ScoopStatus.PENDING.name
            it[Scoops.ownerType]   = OwnerType.USER.name
            it[Scoops.ownerUserId] = userId
            it[Scoops.ownerFeedId] = null
            it[Scoops.storagePath] = storagePath
            it[Scoops.createdAt]   = now
            it[Scoops.updatedAt]   = now
        }
        return ScoopResult.Created(scoopId.toString())
    }

    // ─── Feed ingestion ───────────────────────────────────────────────────────

    suspend fun ingestFeedItem(feedId: UUID, url: String, description: String): ScoopResult = dbQuery {
        val normalizedUrl = UrlNormalizer.normalize(url)
        val existing = ScoopWebLinks.selectAll().where { ScoopWebLinks.normalizedUrl eq normalizedUrl }.firstOrNull()
        if (existing != null) return@dbQuery ScoopResult.Duplicate(existing[ScoopWebLinks.scoopId].toString())
        val now = OffsetDateTime.now()
        val scoopId = UUID.randomUUID()
        Scoops.insert {
            it[id]                 = scoopId
            it[Scoops.description] = description
            it[Scoops.credit]      = null  // feed-ingested items have no explicit credit
            it[type]               = ScoopType.WEB_LINK.name
            it[status]             = ScoopStatus.PENDING.name
            it[ownerType]          = OwnerType.FEED.name
            it[ownerUserId]        = null
            it[ownerFeedId]        = feedId
            it[storagePath]        = null
            it[createdAt]          = now
            it[updatedAt]          = now
        }
        ScoopWebLinks.insert {
            it[ScoopWebLinks.id]            = UUID.randomUUID()
            it[ScoopWebLinks.scoopId]       = scoopId
            it[ScoopWebLinks.normalizedUrl] = normalizedUrl
            it[ScoopWebLinks.originalUrl]   = url
        }
        ScoopResult.Created(scoopId.toString())
    }

    // ─── Listing ──────────────────────────────────────────────────────────────

    suspend fun listScoops(
        status: String? = null,
        type: String? = null,
        page: Int = 0,
        pageSize: Int = 20,
        currentUserId: String? = null
    ): ScoopListResponse = dbQuery {
        val query = Scoops.selectAll().apply {
            status?.let { andWhere { Scoops.status eq it.uppercase() } }
            type?.let { andWhere { Scoops.type eq it.uppercase() } }
        }
        val total = query.count().toInt()
        val rows  = query.limit(pageSize).offset((page * pageSize).toLong()).toList()
        val uid   = currentUserId?.let { UUID.fromString(it) }
        val responseList = mapScoopRows(rows, uid)
        ScoopListResponse(scoops = responseList, total = total)
    }

    suspend fun getScoopById(scoopId: String, currentUserId: String? = null): ScoopResponse? = dbQuery {
        val sid = UUID.fromString(scoopId)
        val row = Scoops.selectAll().where { Scoops.id eq sid }.firstOrNull() ?: return@dbQuery null
        val uid = currentUserId?.let { UUID.fromString(it) }
        val likeCount = ScoopLikes.selectAll().where { ScoopLikes.scoopId eq sid }.count()
        val hasLiked = if (uid != null) {
            ScoopLikes.selectAll().where { (ScoopLikes.scoopId eq sid) and (ScoopLikes.userId eq uid) }.count() > 0
        } else false
        row.toScoopResponse(likeCount = likeCount, hasLiked = hasLiked)
    }

    /**
     * REVIEWER queue: all PENDING scoops, oldest first (fair FIFO processing order).
     * Excludes IN_REVIEW scoops claimed by others so reviewers don't pile on the same item.
     */
    suspend fun listPendingQueue(
        page: Int = 0,
        pageSize: Int = 20,
        currentUserId: String? = null
    ): ScoopListResponse = dbQuery {
        val query = Scoops.selectAll().where { Scoops.status eq ScoopStatus.PENDING.name }
            .orderBy(Scoops.createdAt, SortOrder.ASC)
        val total = query.count().toInt()
        val rows  = query.limit(pageSize).offset((page * pageSize).toLong()).toList()
        val uid   = currentUserId?.let { UUID.fromString(it) }
        val responseList = mapScoopRows(rows, uid)
        ScoopListResponse(scoops = responseList, total = total)
    }

    /**
     * READER feed: APPROVED scoops only, newest first.
     * Postgres will use the partial index idx_scoops_approved_created_desc from V10.
     */
    suspend fun listApprovedFeed(
        type: String? = null,
        page: Int = 0,
        pageSize: Int = 20,
        currentUserId: String? = null
    ): ScoopListResponse = dbQuery {
        val query = Scoops.selectAll().where { Scoops.status eq ScoopStatus.APPROVED.name }.apply {
            type?.let { andWhere { Scoops.type eq it.uppercase() } }
        }.orderBy(Scoops.createdAt, SortOrder.DESC)
        val total = query.count().toInt()
        val rows  = query.limit(pageSize).offset((page * pageSize).toLong()).toList()
        val uid   = currentUserId?.let { UUID.fromString(it) }
        val responseList = mapScoopRows(rows, uid)
        ScoopListResponse(scoops = responseList, total = total)
    }

    // ─── Moderation ───────────────────────────────────────────────────────────

    suspend fun claimScoop(scoopId: String, reviewerId: String): ModResult = dbQuery {
        val sid = UUID.fromString(scoopId)
        val row = Scoops.selectAll().where { Scoops.id eq sid }.firstOrNull() ?: return@dbQuery ModResult.NotFound
        if (row[Scoops.status] != ScoopStatus.PENDING.name)
            return@dbQuery ModResult.WrongState("Scoop is not PENDING (current: ${row[Scoops.status]})")
        Scoops.update({ Scoops.id eq sid }) {
            it[status]          = ScoopStatus.IN_REVIEW.name
            it[Scoops.reviewerId] = UUID.fromString(reviewerId)
            it[updatedAt]       = OffsetDateTime.now()
        }
        ModResult.Ok
    }

    suspend fun approveScoop(scoopId: String, reviewerId: String, notes: String?): ModResult = dbQuery {
        updateReviewStatus(scoopId, reviewerId, ScoopStatus.APPROVED, notes)
    }

    suspend fun rejectScoop(scoopId: String, reviewerId: String, notes: String?): ModResult = dbQuery {
        updateReviewStatus(scoopId, reviewerId, ScoopStatus.REJECTED, notes)
    }

    private fun updateReviewStatus(scoopId: String, reviewerId: String, newStatus: ScoopStatus, notes: String?): ModResult {
        val sid = UUID.fromString(scoopId)
        val rid = UUID.fromString(reviewerId)
        val row = Scoops.selectAll().where { Scoops.id eq sid }.firstOrNull() ?: return ModResult.NotFound
        if (row[Scoops.status] != ScoopStatus.IN_REVIEW.name)
            return ModResult.WrongState("Scoop is not IN_REVIEW (current: ${row[Scoops.status]})")
        if (row[Scoops.reviewerId] != rid)
            return ModResult.Forbidden("Only the reviewer who claimed this Scoop can decide it")
        val now = OffsetDateTime.now()
        Scoops.update({ Scoops.id eq sid }) {
            it[status]            = newStatus.name
            it[reviewerNotes]     = notes
            it[reviewedAt]        = now
            it[updatedAt]         = now
        }
        return ModResult.Ok
    }

    /**
     * ADMIN+REVIEWER override: directly sets the status of any already-decided scoop
     * (APPROVED or REJECTED) without going through the claim flow.
     * Also works on PENDING/IN_REVIEW if needed (e.g. emergency rejection).
     */
    suspend fun overrideScoop(
        scoopId: String,
        adminReviewerId: String,
        newStatus: ScoopStatus,
        notes: String?
    ): ModResult = dbQuery {
        val sid = UUID.fromString(scoopId)
        val row = Scoops.selectAll().where { Scoops.id eq sid }.firstOrNull()
            ?: return@dbQuery ModResult.NotFound
        // Prevent no-op overrides (same status)
        if (row[Scoops.status] == newStatus.name)
            return@dbQuery ModResult.WrongState("Scoop is already ${newStatus.name}")
        val now = OffsetDateTime.now()
        Scoops.update({ Scoops.id eq sid }) {
            it[status]            = newStatus.name
            it[Scoops.reviewerId] = UUID.fromString(adminReviewerId)
            it[reviewerNotes]     = notes
            it[reviewedAt]        = now
            it[updatedAt]         = now
        }
        ModResult.Ok
    }

    // ─── Likes ────────────────────────────────────────────────────────────────

    /**
     * Idempotently likes an APPROVED scoop for the given user.
     * Returns NotFound if scoop does not exist or is not APPROVED.
     */
    suspend fun likeScoop(scoopId: String, userId: String): LikeResult = dbQuery {
        val sid = UUID.fromString(scoopId)
        val uid = UUID.fromString(userId)
        val scoop = Scoops.selectAll().where { Scoops.id eq sid }.firstOrNull()
            ?: return@dbQuery LikeResult.NotFound

        if (scoop[Scoops.status] != ScoopStatus.APPROVED.name) {
            return@dbQuery LikeResult.NotFound
        }

        ScoopLikes.insertIgnore {
            it[ScoopLikes.scoopId]   = sid
            it[ScoopLikes.userId]    = uid
            it[ScoopLikes.createdAt] = OffsetDateTime.now()
        }

        val totalLikes = ScoopLikes.selectAll().where { ScoopLikes.scoopId eq sid }.count()
        LikeResult.Success(liked = true, likeCount = totalLikes)
    }

    /**
     * Idempotently removes a like from an APPROVED scoop for the given user.
     * Returns NotFound if scoop does not exist or is not APPROVED.
     */
    suspend fun unlikeScoop(scoopId: String, userId: String): LikeResult = dbQuery {
        val sid = UUID.fromString(scoopId)
        val uid = UUID.fromString(userId)
        val scoop = Scoops.selectAll().where { Scoops.id eq sid }.firstOrNull()
            ?: return@dbQuery LikeResult.NotFound

        if (scoop[Scoops.status] != ScoopStatus.APPROVED.name) {
            return@dbQuery LikeResult.NotFound
        }

        ScoopLikes.deleteWhere {
            (ScoopLikes.scoopId eq sid) and (ScoopLikes.userId eq uid)
        }

        val totalLikes = ScoopLikes.selectAll().where { ScoopLikes.scoopId eq sid }.count()
        LikeResult.Success(liked = false, likeCount = totalLikes)
    }

    // ─── Submitters ───────────────────────────────────────────────────────────

    suspend fun getSubmitters(scoopId: String): List<ScoopSubmitterResponse> = dbQuery {
        (ScoopLinkSubmitters innerJoin Users)
            .selectAll()
            .where { ScoopLinkSubmitters.scoopId eq UUID.fromString(scoopId) }
            .map {
                ScoopSubmitterResponse(
                    userId      = it[Users.id].toString(),
                    email       = it[Users.email],
                    displayName = it[Users.displayName],
                    submittedAt = it[ScoopLinkSubmitters.submittedAt].toString()
                )
            }
    }

    // ─── Mapping helpers ──────────────────────────────────────────────────────

    private fun mapScoopRows(
        rows: List<ResultRow>,
        currentUserId: UUID?
    ): List<ScoopResponse> {
        if (rows.isEmpty()) return emptyList()
        val scoopIds = rows.map { it[Scoops.id] }

        val likeCounts: Map<UUID, Long> = ScoopLikes
            .select(ScoopLikes.scoopId, ScoopLikes.scoopId.count())
            .where { ScoopLikes.scoopId inList scoopIds }
            .groupBy(ScoopLikes.scoopId)
            .associate { it[ScoopLikes.scoopId] to it[ScoopLikes.scoopId.count()] }

        val userLikedScoops: Set<UUID> = if (currentUserId != null) {
            ScoopLikes
                .select(ScoopLikes.scoopId)
                .where { (ScoopLikes.scoopId inList scoopIds) and (ScoopLikes.userId eq currentUserId) }
                .map { it[ScoopLikes.scoopId] }
                .toSet()
        } else emptySet()

        return rows.map { row ->
            val sid = row[Scoops.id]
            row.toScoopResponse(
                likeCount = likeCounts[sid] ?: 0L,
                hasLiked = userLikedScoops.contains(sid)
            )
        }
    }

    private fun ResultRow.toScoopResponse(
        likeCount: Long = 0,
        hasLiked: Boolean = false
    ): ScoopResponse {
        val sid = this[Scoops.id]
        val webLink = if (this[Scoops.type] == ScoopType.WEB_LINK.name) {
            ScoopWebLinks.selectAll().where { ScoopWebLinks.scoopId eq sid }.firstOrNull()?.let {
                WebLinkDetail(
                    originalUrl   = it[ScoopWebLinks.originalUrl],
                    normalizedUrl = it[ScoopWebLinks.normalizedUrl]
                )
            }
        } else null
        return ScoopResponse(
            id            = sid.toString(),
            description   = this[Scoops.description],
            type          = this[Scoops.type],
            status        = this[Scoops.status],
            credit        = this[Scoops.credit],
            ownerType     = this[Scoops.ownerType],
            ownerUserId   = this[Scoops.ownerUserId]?.toString(),
            ownerFeedId   = this[Scoops.ownerFeedId]?.toString(),
            storagePath   = this[Scoops.storagePath],
            webLink       = webLink,
            reviewerId    = this[Scoops.reviewerId]?.toString(),
            reviewedAt    = this[Scoops.reviewedAt]?.toString(),
            reviewerNotes = this[Scoops.reviewerNotes],
            createdAt     = this[Scoops.createdAt].toString(),
            updatedAt     = this[Scoops.updatedAt].toString(),
            likeCount     = likeCount,
            hasLiked      = hasLiked
        )
    }

    // ─── Result ADTs ──────────────────────────────────────────────────────────

    sealed class ScoopResult {
        data class Created(val scoopId: String) : ScoopResult()
        data class Duplicate(val existingScoopId: String) : ScoopResult()
        data class InvalidType(val type: String) : ScoopResult()
        data class Error(val message: String) : ScoopResult()
    }

    sealed class ModResult {
        object Ok : ModResult()
        object NotFound : ModResult()
        data class WrongState(val message: String) : ModResult()
        data class Forbidden(val message: String) : ModResult()
    }

    sealed class LikeResult {
        data class Success(val liked: Boolean, val likeCount: Long) : LikeResult()
        object NotFound : LikeResult()
    }
}
