package com.seejo.newspaper.api.routes

import com.seejo.newspaper.api.domain.models.AuthPrincipal
import com.seejo.newspaper.api.domain.models.RoleName
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

/**
 * Checks that the authenticated principal holds at least one of [roles].
 * On failure, responds with 401 or 403 and returns null so the caller can early-return.
 */
suspend fun RoutingContext.requireRole(vararg roles: RoleName): AuthPrincipal? {
    val principal = call.principal<AuthPrincipal>()
        ?: run { call.respond(HttpStatusCode.Unauthorized); return null }
    if (!principal.hasAnyRole(*roles)) {
        call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Insufficient permissions"))
        return null
    }
    return principal
}
