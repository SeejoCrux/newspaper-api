package com.seejo.newspaper.api.domain.models

import kotlinx.serialization.Serializable

@Serializable
data class TagCountPair(
    val tag: String,
    val count: Int
)

@Serializable
data class CreatePrintRequest(
    val sections: List<TagCountPair>
)

@Serializable
data class PrintPageResponse(
    val id: String,
    val pageNumber: Int,
    val scoopId: String?,
    val isRandom: Boolean,
    val title: String,
    val contentType: String,
    val credit: String?,
    val ownerInfo: String?,
    val webLinkUrl: String?,
    val contentPath: String?,
    val screenshotPath: String?
)

@Serializable
data class PrintSectionResponse(
    val id: String,
    val tagName: String,
    val ordinal: Int,
    val pages: List<PrintPageResponse>
)

@Serializable
data class PrintResponse(
    val id: String,
    val createdAt: String,
    val createdByUserId: String?,
    val status: String,
    val sections: List<PrintSectionResponse>
)

@Serializable
data class PrintSummaryResponse(
    val id: String,
    val createdAt: String,
    val createdByUserId: String?,
    val status: String,
    val sectionCount: Int,
    val pageCount: Int
)

@Serializable
data class PrintListResponse(
    val prints: List<PrintSummaryResponse>,
    val total: Int
)
