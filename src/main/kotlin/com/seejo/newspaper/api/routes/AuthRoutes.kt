package com.seejo.newspaper.api.routes

import com.seejo.newspaper.api.domain.models.AuthPrincipal
import com.seejo.newspaper.api.services.AuthService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.authRoutes(authService: AuthService) {

    /**
     * GET /auth/google
     * Redirects the user agent to Google's OAuth 2.0 consent screen.
     */
    get("/auth/google") {
        call.respondRedirect(authService.buildGoogleAuthUrl())
    }

    /**
     * GET /auth/google/callback?code=...
     * Exchanges the authorisation code for a Google ID token, upserts the user,
     * and returns a signed JWT.
     */
    get("/auth/google/callback") {
        val code = call.request.queryParameters["code"]
            ?: return@get call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing 'code' parameter"))

        val tokenResponse = authService.handleGoogleCallback(code)
        call.respond(HttpStatusCode.OK, tokenResponse)
    }

    /**
     * GET /auth/me  [authenticated]
     * Returns the authenticated user's profile and roles.
     */
    authenticate("jwt-auth") {
        get("/auth/me") {
            val principal = call.principal<AuthPrincipal>()!!
            call.respond(HttpStatusCode.OK, mapOf(
                "userId" to principal.userId,
                "email"  to principal.email,
                "roles"  to principal.roles
            ))
        }
    }
}
