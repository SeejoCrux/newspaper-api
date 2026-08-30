package com.seejo.newspaper.api.domain.models

import kotlinx.serialization.Serializable

enum class ScoopType { IMAGE, WEB_LINK, REACTION }
enum class ScoopStatus { PENDING, IN_REVIEW, APPROVED, REJECTED }
enum class OwnerType { USER, FEED }

// ─── Requests ────────────────────────────────────────────────────────────────

@Serializable
data class SubmitScoopRequest(
    val description: String,
    /** Credit for the original creator/source — may differ from the submitting user. Optional. */
    val credit: String? = null,
    val type: String,         // IMAGE | WEB_LINK | REACTION
    /** For WEB_LINK: the URL. For IMAGE/REACTION: a filename hint; actual bytes handled separately. */
    val content: String
)

@Serializable
data class ReviewDecisionRequest(
    val notes: String? = null,
    /** Required when approving a scoop: at least 1 tag is required. */
    val tags: List<String> = emptyList()
)

@Serializable
data class OverrideScoopRequest(
    /** Target status — must be APPROVED or REJECTED */
    val status: String,
    val notes: String? = null,
    /** Optional tags to apply when overriding status. */
    val tags: List<String>? = null
)

// ─── Responses ───────────────────────────────────────────────────────────────

@Serializable
data class ScoopResponse(
    val id: String,
    val description: String,
    val type: String,
    val status: String,
    /** Credit for the original creator/source. Null for feed-ingested scoops. */
    val credit: String?,
    val ownerType: String,
    val ownerUserId: String?,
    val ownerFeedId: String?,
    /** Non-null for IMAGE / REACTION */
    val storagePath: String?,
    /** Non-null for WEB_LINK */
    val webLink: WebLinkDetail?,
    val reviewerId: String?,
    val reviewedAt: String?,
    val reviewerNotes: String?,
    val createdAt: String,
    val updatedAt: String,
    val likeCount: Long = 0,
    val hasLiked: Boolean = false,
    val tags: List<String> = emptyList()
)

@Serializable
data class LikeResponse(
    val liked: Boolean,
    val likeCount: Long
)

@Serializable
data class WebLinkDetail(
    val originalUrl: String,
    val normalizedUrl: String
)

@Serializable
data class ScoopSubmitterResponse(
    val userId: String,
    val email: String,
    val displayName: String,
    val submittedAt: String
)

@Serializable
data class ScoopListResponse(
    val scoops: List<ScoopResponse>,
    val total: Int
)
