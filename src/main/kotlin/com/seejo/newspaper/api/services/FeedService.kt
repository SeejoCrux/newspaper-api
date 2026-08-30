package com.seejo.newspaper.api.services

import com.seejo.newspaper.api.db.DatabaseFactory.dbQuery
import com.seejo.newspaper.api.db.tables.PublicFeeds
import com.seejo.newspaper.api.domain.models.CreateFeedRequest
import com.seejo.newspaper.api.domain.models.FeedResponse
import com.seejo.newspaper.api.domain.models.UpdateFeedRequest
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.time.OffsetDateTime
import java.util.UUID

class FeedService {

    suspend fun listFeeds(): List<FeedResponse> = dbQuery {
        PublicFeeds.selectAll().map { it.toResponse() }
    }

    suspend fun getFeedById(feedId: String): FeedResponse? = dbQuery {
        PublicFeeds.selectAll().where { PublicFeeds.id eq UUID.fromString(feedId) }
            .firstOrNull()
            ?.toResponse()
    }

    suspend fun createFeed(request: CreateFeedRequest, createdByUserId: String): FeedResponse = dbQuery {
        val now = OffsetDateTime.now()
        val id  = UUID.randomUUID()
        PublicFeeds.insert {
            it[PublicFeeds.id]              = id
            it[name]                        = request.name
            it[url]                         = request.url
            it[pollIntervalSeconds]         = request.pollIntervalSeconds
            it[lastPolledAt]                = null
            it[createdAt]                   = now
            it[PublicFeeds.createdByUserId] = UUID.fromString(createdByUserId)
        }
        PublicFeeds.selectAll().where { PublicFeeds.id eq id }.first().toResponse()
    }

    suspend fun updateFeed(feedId: String, request: UpdateFeedRequest): FeedResponse? = dbQuery {
        val uid = UUID.fromString(feedId)
        val updated = PublicFeeds.update({ PublicFeeds.id eq uid }) { stmt ->
            request.name?.let { stmt[name] = it }
            request.url?.let { stmt[url] = it }
            request.pollIntervalSeconds?.let { stmt[pollIntervalSeconds] = it }
        }
        if (updated == 0) null
        else PublicFeeds.selectAll().where { PublicFeeds.id eq uid }.firstOrNull()?.toResponse()
    }

    suspend fun deleteFeed(feedId: String): Boolean = dbQuery {
        val deleted = PublicFeeds.deleteWhere { id eq UUID.fromString(feedId) }
        deleted > 0
    }

    suspend fun markPolled(feedId: UUID) = dbQuery {
        PublicFeeds.update({ PublicFeeds.id eq feedId }) {
            it[lastPolledAt] = OffsetDateTime.now()
        }
    }

    suspend fun getFeedsDue(): List<FeedRow> = dbQuery {
        val now = OffsetDateTime.now()
        PublicFeeds.selectAll().mapNotNull { row ->
            val lastPolled  = row[PublicFeeds.lastPolledAt]
            val intervalSec = row[PublicFeeds.pollIntervalSeconds].toLong()
            val isDue = lastPolled == null || lastPolled.plusSeconds(intervalSec).isBefore(now)
            if (isDue) FeedRow(
                id                  = row[PublicFeeds.id],
                feedId              = row[PublicFeeds.id],
                url                 = row[PublicFeeds.url],
                name                = row[PublicFeeds.name],
                pollIntervalSeconds = intervalSec
            ) else null
        }
    }

    data class FeedRow(
        val id: UUID,
        val feedId: UUID,
        val url: String,
        val name: String,
        val pollIntervalSeconds: Long
    )

    private fun ResultRow.toResponse() = FeedResponse(
        id                  = this[PublicFeeds.id].toString(),
        name                = this[PublicFeeds.name],
        url                 = this[PublicFeeds.url],
        pollIntervalSeconds = this[PublicFeeds.pollIntervalSeconds],
        lastPolledAt        = this[PublicFeeds.lastPolledAt]?.toString(),
        createdAt           = this[PublicFeeds.createdAt].toString(),
        createdByUserId     = this[PublicFeeds.createdByUserId].toString()
    )
}
