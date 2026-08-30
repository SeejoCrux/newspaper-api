package com.seejo.newspaper.api.routes

import com.seejo.newspaper.api.domain.models.CreatePrintRequest
import com.seejo.newspaper.api.domain.models.PublishNewspaperRequest
import com.seejo.newspaper.api.domain.models.RoleName
import com.seejo.newspaper.api.services.NewspaperService
import com.seejo.newspaper.api.services.PrintService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.printRoutes(
    printService: PrintService,
    newspaperService: NewspaperService
) {
    authenticate("jwt-auth") {
        route("/prints") {

            /** POST /prints — generate a new Print draft instance (SUPER_ADMIN only) */
            post {
                val principal = requireRole(RoleName.SUPER_ADMIN) ?: return@post
                val request = call.receive<CreatePrintRequest>()
                if (request.sections.isEmpty()) {
                    return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "At least one section is required"))
                }
                val print = printService.createPrint(request, principal.userId)
                call.respond(HttpStatusCode.Created, print)
            }

            /** GET /prints — list all Print drafts (SUPER_ADMIN only) */
            get {
                requireRole(RoleName.SUPER_ADMIN) ?: return@get
                val page     = call.request.queryParameters["page"]?.toIntOrNull() ?: 0
                val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull()?.coerceIn(1, 100) ?: 20
                call.respond(HttpStatusCode.OK, printService.listPrints(page, pageSize))
            }

            route("/{id}") {

                /** GET /prints/{id} — get a specific Print draft (SUPER_ADMIN only) */
                get {
                    requireRole(RoleName.SUPER_ADMIN) ?: return@get
                    val print = printService.getPrint(call.parameters["id"]!!)
                        ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Print not found"))
                    call.respond(HttpStatusCode.OK, print)
                }

                /** DELETE /prints/{id} — discard an unreleased Print draft (SUPER_ADMIN only) */
                delete {
                    requireRole(RoleName.SUPER_ADMIN) ?: return@delete
                    val discarded = printService.discardPrint(call.parameters["id"]!!)
                    if (discarded) {
                        call.respond(HttpStatusCode.OK, mapOf("status" to "DISCARDED"))
                    } else {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Print not found or already published"))
                    }
                }

                /** POST /prints/{id}/publish — publish Print into a permanent Newspaper (SUPER_ADMIN only) */
                post("/publish") {
                    val principal = requireRole(RoleName.SUPER_ADMIN) ?: return@post
                    val request = call.receive<PublishNewspaperRequest>()
                    if (request.headline.isBlank()) {
                        return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Headline is required"))
                    }
                    if (request.message.length > 100) {
                        return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Message must not exceed 100 characters"))
                    }

                    try {
                        val newspaper = newspaperService.publishNewspaper(
                            printId = call.parameters["id"]!!,
                            request = request,
                            publishedByUserId = principal.userId
                        )
                        call.respond(HttpStatusCode.Created, newspaper)
                    } catch (e: Exception) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to (e.message ?: "Failed to publish newspaper")))
                    }
                }
            }
        }
    }
}
