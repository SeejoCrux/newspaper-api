package com.seejo.newspaper.api.domain.models

import kotlinx.serialization.Serializable

/** Canonical role names — must match the values seeded in V8. */
enum class RoleName { READER, REVIEWER, ADMIN, SUPER_ADMIN }

@Serializable
data class UserProfile(
    val id: String,
    val email: String,
    val displayName: String,
    val avatarUrl: String?,
    val roles: List<String>,
    val createdAt: String
)

@Serializable
data class UserSummary(
    val id: String,
    val email: String,
    val displayName: String,
    val avatarUrl: String?,
    val roles: List<String>
)
