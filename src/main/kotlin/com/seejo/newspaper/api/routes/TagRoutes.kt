package com.seejo.newspaper.api.routes

import com.seejo.newspaper.api.domain.models.RoleName
import com.seejo.newspaper.api.services.TagService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

/**
 * GET /tags — paginated list of unique tags with scoop counts.
 * Optional query param `query` for autocomplete/filtering.
 * Accessible to any authenticated user (READER+).
 */
fun Route.tagRoutes(tagService: TagService) {
    authenticate("jwt-auth") {
        get("/tags") {
            requireRole(RoleName.READER, RoleName.REVIEWER, RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@get
            val query    = call.request.queryParameters["query"]
            val page     = call.request.queryParameters["page"]?.toIntOrNull() ?: 0
            val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull()?.coerceIn(1, 100) ?: 20
            call.respond(HttpStatusCode.OK, tagService.listTags(query, page, pageSize))
        }
    }
}
