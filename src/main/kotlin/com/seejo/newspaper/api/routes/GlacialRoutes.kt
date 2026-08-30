package com.seejo.newspaper.api.routes

import com.seejo.newspaper.api.domain.models.RoleName
import com.seejo.newspaper.api.services.GlacialArchiveService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.UUID

fun Route.glacialRoutes(glacialArchiveService: GlacialArchiveService) {
    authenticate("jwt-auth") {
        route("/admin/glacial") {

            /** GET /admin/glacial — view paginated glacial content items (ADMIN+) */
            get {
                requireRole(RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@get
                val page     = call.request.queryParameters["page"]?.toIntOrNull() ?: 0
                val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull()?.coerceIn(1, 100) ?: 20
                call.respond(HttpStatusCode.OK, glacialArchiveService.listGlacialContent(page, pageSize))
            }

            /** POST /admin/glacial/{id}/thaw — thaw a glacial item back to PENDING queue (ADMIN+) */
            post("/{id}/thaw") {
                requireRole(RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@post
                val gid = runCatching { UUID.fromString(call.parameters["id"]!!) }.getOrNull()
                    ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid glacial ID"))

                val response = glacialArchiveService.thawContent(gid)
                    ?: return@post call.respond(HttpStatusCode.NotFound, mapOf("error" to "Glacial content not found"))

                call.respond(HttpStatusCode.OK, response)
            }
        }
    }
}
