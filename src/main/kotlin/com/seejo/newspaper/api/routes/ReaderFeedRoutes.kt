package com.seejo.newspaper.api.routes

import com.seejo.newspaper.api.domain.models.RoleName
import com.seejo.newspaper.api.services.ScoopService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

/**
 * GET /feed — paginated list of APPROVED scoops for Readers.
 * Strictly sorted by created_at DESC (newest first).
 * Postgres uses the partial index idx_scoops_approved_created_desc (V10 migration).
 *
 * Query params:
 *   type     (optional) IMAGE | WEB_LINK | REACTION
 *   tags     (optional, comma-separated or repeated) e.g. `?tags=tech_news,ai`
 *   page     (default 0)
 *   pageSize (default 20, max 100)
 *
 * Required role: any authenticated user (READER+)
 */
fun Route.readerFeedRoutes(scoopService: ScoopService) {
    authenticate("jwt-auth") {
        get("/feed") {
            val principal = requireRole(RoleName.READER, RoleName.REVIEWER, RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@get
            val type     = call.request.queryParameters["type"]
            val rawTags  = call.request.queryParameters.getAll("tags")
                ?.flatMap { it.split(",") }
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
            val tagsParam = rawTags?.takeIf { it.isNotEmpty() }
            val page     = call.request.queryParameters["page"]?.toIntOrNull() ?: 0
            val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull()?.coerceIn(1, 100) ?: 20

            call.respond(HttpStatusCode.OK, scoopService.listApprovedFeed(type, tagsParam, page, pageSize, principal.userId))
        }
    }
}
