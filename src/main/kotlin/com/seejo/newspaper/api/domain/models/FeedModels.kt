package com.seejo.newspaper.api.domain.models

import kotlinx.serialization.Serializable

// ─── Requests ────────────────────────────────────────────────────────────────

@Serializable
data class CreateFeedRequest(
    val name: String,
    val url: String,
    val pollIntervalSeconds: Int = 900
)

@Serializable
data class UpdateFeedRequest(
    val name: String? = null,
    val url: String? = null,
    val pollIntervalSeconds: Int? = null
)

// ─── Responses ───────────────────────────────────────────────────────────────

@Serializable
data class FeedResponse(
    val id: String,
    val name: String,
    val url: String,
    val pollIntervalSeconds: Int,
    val lastPolledAt: String?,
    val createdAt: String,
    val createdByUserId: String
)
