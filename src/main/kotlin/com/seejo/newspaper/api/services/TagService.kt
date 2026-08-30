package com.seejo.newspaper.api.services

import com.seejo.newspaper.api.db.DatabaseFactory.dbQuery
import com.seejo.newspaper.api.db.tables.ScoopTags
import com.seejo.newspaper.api.db.tables.Tags
import com.seejo.newspaper.api.domain.models.TagListResponse
import com.seejo.newspaper.api.domain.models.TagResponse
import com.seejo.newspaper.api.util.TagNormalizer
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import java.time.OffsetDateTime
import java.util.UUID

class TagService {

    /**
     * Lists unique tags with their scoop usage counts.
     * Optionally filters by name prefix/substring with [query].
     * Ordered by usage count DESC, then name ASC.
     */
    suspend fun listTags(query: String? = null, page: Int = 0, pageSize: Int = 20): TagListResponse = dbQuery {
        val countExpression = ScoopTags.scoopId.count()
        val normalizedQuery = query?.let { TagNormalizer.normalize(it) }?.takeIf { it.isNotBlank() }

        val baseQuery = (Tags leftJoin ScoopTags)
            .select(Tags.id, Tags.name, countExpression)
            .apply {
                if (normalizedQuery != null) {
                    where { Tags.name like "%$normalizedQuery%" }
                }
            }
            .groupBy(Tags.id, Tags.name)

        val total = Tags.selectAll().apply {
            if (normalizedQuery != null) {
                where { Tags.name like "%$normalizedQuery%" }
            }
        }.count().toInt()

        val rows = baseQuery
            .orderBy(countExpression to SortOrder.DESC, Tags.name to SortOrder.ASC)
            .limit(pageSize)
            .offset((page * pageSize).toLong())
            .map {
                TagResponse(
                    id = it[Tags.id].toString(),
                    name = it[Tags.name],
                    scoopCount = it[countExpression]
                )
            }

        TagListResponse(tags = rows, total = total)
    }

    /**
     * Resolves or creates tag entities for the given normalized tag names.
     * Returns a map of normalized tag name to Tag UUID.
     */
    fun getOrCreateTagIds(normalizedNames: List<String>): Map<String, UUID> {
        if (normalizedNames.isEmpty()) return emptyMap()

        val existing = Tags.selectAll()
            .where { Tags.name inList normalizedNames }
            .associate { it[Tags.name] to it[Tags.id] }

        val missing = normalizedNames.filterNot { existing.containsKey(it) }
        val now = OffsetDateTime.now()
        val created = mutableMapOf<String, UUID>()

        missing.forEach { tagName ->
            val id = UUID.randomUUID()
            Tags.insertIgnore {
                it[Tags.id] = id
                it[Tags.name] = tagName
                it[Tags.createdAt] = now
            }
            // Fetch back to handle race conditions / ignore collisions
            val tagId = Tags.selectAll().where { Tags.name eq tagName }.first()[Tags.id]
            created[tagName] = tagId
        }

        return existing + created
    }

    /**
     * Replaces the entire set of tags for a scoop with [normalizedNames].
     */
    fun setScoopTags(scoopId: UUID, normalizedNames: List<String>) {
        ScoopTags.deleteWhere { ScoopTags.scoopId eq scoopId }
        if (normalizedNames.isEmpty()) return

        val tagMap = getOrCreateTagIds(normalizedNames)
        val now = OffsetDateTime.now()

        normalizedNames.forEach { tagName ->
            val tagId = tagMap[tagName] ?: return@forEach
            ScoopTags.insertIgnore {
                it[ScoopTags.scoopId] = scoopId
                it[ScoopTags.tagId] = tagId
                it[ScoopTags.createdAt] = now
            }
        }
    }

    /**
     * Appends tags to a scoop without removing existing ones.
     */
    fun addScoopTags(scoopId: UUID, normalizedNames: List<String>) {
        if (normalizedNames.isEmpty()) return
        val tagMap = getOrCreateTagIds(normalizedNames)
        val now = OffsetDateTime.now()

        normalizedNames.forEach { tagName ->
            val tagId = tagMap[tagName] ?: return@forEach
            ScoopTags.insertIgnore {
                it[ScoopTags.scoopId] = scoopId
                it[ScoopTags.tagId] = tagId
                it[ScoopTags.createdAt] = now
            }
        }
    }

    /**
     * Removes a single tag from a scoop. Returns true if deleted.
     */
    fun removeScoopTag(scoopId: UUID, normalizedName: String): Boolean {
        val tagRow = Tags.selectAll().where { Tags.name eq normalizedName }.firstOrNull()
            ?: return false
        val deleted = ScoopTags.deleteWhere {
            (ScoopTags.scoopId eq scoopId) and (ScoopTags.tagId eq tagRow[Tags.id])
        }
        return deleted > 0
    }

    /**
     * Batch queries tags for a list of scoop IDs.
     */
    fun getTagsForScoops(scoopIds: List<UUID>): Map<UUID, List<String>> {
        if (scoopIds.isEmpty()) return emptyMap()

        val results = (ScoopTags innerJoin Tags)
            .select(ScoopTags.scoopId, Tags.name)
            .where { ScoopTags.scoopId inList scoopIds }
            .orderBy(Tags.name, SortOrder.ASC)

        val map = mutableMapOf<UUID, MutableList<String>>()
        results.forEach { row ->
            val sid = row[ScoopTags.scoopId]
            val tagName = row[Tags.name]
            map.getOrPut(sid) { mutableListOf() }.add(tagName)
        }
        return map
    }
}
