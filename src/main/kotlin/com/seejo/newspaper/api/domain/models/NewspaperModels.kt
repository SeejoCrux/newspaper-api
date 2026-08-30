package com.seejo.newspaper.api.domain.models

import kotlinx.serialization.Serializable

@Serializable
enum class ArchiveRule {
    NO_ARCHIVE,
    ARCHIVE_PUBLISHED_ONLY,
    ARCHIVE_PERIOD
}

@Serializable
data class PublishNewspaperRequest(
    val headline: String,
    val message: String,
    val archiveRule: ArchiveRule = ArchiveRule.ARCHIVE_PERIOD
)

@Serializable
data class DeleteNewspaperRequest(
    val reason: String
)

@Serializable
data class NewspaperResponse(
    val id: String,
    val printId: String,
    val issueNumber: Int,
    val headline: String,
    val message: String,
    val archiveRule: String,
    val createdAt: String,
    val downloadUrl: String,
    val isDeleted: Boolean = false,
    val deletedAt: String? = null,
    val deletionReason: String? = null
)

@Serializable
data class NewspaperListResponse(
    val newspapers: List<NewspaperResponse>,
    val total: Int
)
