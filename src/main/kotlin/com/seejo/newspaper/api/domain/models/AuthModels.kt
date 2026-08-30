package com.seejo.newspaper.api.domain.models

import io.ktor.server.auth.Principal
import kotlinx.serialization.Serializable

@Serializable
data class AuthTokenResponse(
    val accessToken: String,
    val tokenType: String = "Bearer",
    val expiresInSeconds: Long
)

/** Internal principal extracted from a validated JWT. Implements Ktor's [Principal] interface. */
data class AuthPrincipal(
    val userId: String,
    val email: String,
    val roles: List<String>
) : Principal {
    fun hasRole(role: RoleName): Boolean = roles.contains(role.name)
    fun hasAnyRole(vararg allowed: RoleName): Boolean = allowed.any { hasRole(it) }
}
