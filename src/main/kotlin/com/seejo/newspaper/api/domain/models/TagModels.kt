package com.seejo.newspaper.api.domain.models

import kotlinx.serialization.Serializable

@Serializable
data class TagResponse(
    val id: String,
    val name: String,
    val scoopCount: Long
)

@Serializable
data class TagListResponse(
    val tags: List<TagResponse>,
    val total: Int
)

@Serializable
data class UpdateTagsRequest(
    val tags: List<String>
)
