package com.seejo.newspaper.api.domain.models

import kotlinx.serialization.Serializable

@Serializable
data class GlacialContentResponse(
    val id: String,
    val originalScoopId: String,
    val description: String,
    val type: String,
    val credit: String?,
    val ownerType: String,
    val ownerUserId: String?,
    val ownerFeedId: String?,
    val webLinkUrl: String?,
    val compressedStoragePath: String,
    val archivedAt: String,
    val archivedByNewspaperId: String?
)

@Serializable
data class GlacialListResponse(
    val items: List<GlacialContentResponse>,
    val total: Int
)

@Serializable
data class ThawResponse(
    val thawedScoopId: String,
    val status: String = "PENDING",
    val message: String = "Content thawed successfully and queued for moderation"
)
