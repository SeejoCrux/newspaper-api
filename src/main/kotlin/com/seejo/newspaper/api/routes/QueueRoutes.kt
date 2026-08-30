package com.seejo.newspaper.api.routes

import com.seejo.newspaper.api.domain.models.RoleName
import com.seejo.newspaper.api.services.ScoopService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

/**
 * GET /queue — paginated list of PENDING scoops for the REVIEWER moderation queue.
 * Ordered oldest-first so reviewers work through a fair FIFO queue.
 *
 * Query params:
 *   page     (default 0)
 *   pageSize (default 20, max 100)
 *
 * Required role: REVIEWER or ADMIN or SUPER_ADMIN
 */
fun Route.queueRoutes(scoopService: ScoopService) {
    authenticate("jwt-auth") {
        get("/queue") {
            val principal = requireRole(RoleName.REVIEWER, RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@get
            val page     = call.request.queryParameters["page"]?.toIntOrNull() ?: 0
            val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull()?.coerceIn(1, 100) ?: 20
            call.respond(HttpStatusCode.OK, scoopService.listPendingQueue(page, pageSize, principal.userId))
        }
    }
}
