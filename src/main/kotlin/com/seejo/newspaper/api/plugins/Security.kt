package com.seejo.newspaper.api.plugins

import com.seejo.newspaper.api.config.AppConfig
import com.seejo.newspaper.api.domain.models.AuthPrincipal
import com.seejo.newspaper.api.services.AuthService
import io.ktor.server.application.*
import io.ktor.server.auth.*

/**
 * Installs Ktor's Authentication plugin with a Bearer-token scheme.
 * Token validation is delegated to [AuthService.validateToken] so that key config
 * lives in one place. On success, the [AuthPrincipal] is stored as the call principal.
 */
fun Application.configureSecurity(authService: AuthService) {
    install(Authentication) {
        bearer("jwt-auth") {
            realm = AppConfig.jwtAudience
            authenticate { tokenCredential ->
                authService.validateToken(tokenCredential.token)
            }
        }
    }
}
