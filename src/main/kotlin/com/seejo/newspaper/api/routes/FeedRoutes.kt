package com.seejo.newspaper.api.routes

import com.seejo.newspaper.api.domain.models.CreateFeedRequest
import com.seejo.newspaper.api.domain.models.RoleName
import com.seejo.newspaper.api.domain.models.UpdateFeedRequest
import com.seejo.newspaper.api.services.FeedService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.feedRoutes(feedService: FeedService) {

    authenticate("jwt-auth") {
        route("/feeds") {

            /** GET /feeds — list all managed public feeds (Reviewer+) */
            get {
                requireRole(RoleName.REVIEWER, RoleName.SUPER_ADMIN) ?: return@get
                call.respond(HttpStatusCode.OK, feedService.listFeeds())
            }

            /** POST /feeds — add a new feed (Reviewer+) */
            post {
                val principal = requireRole(RoleName.REVIEWER, RoleName.SUPER_ADMIN) ?: return@post
                val request = call.receive<CreateFeedRequest>()
                val feed = feedService.createFeed(request, principal.userId)
                call.respond(HttpStatusCode.Created, feed)
            }

            route("/{id}") {

                /** GET /feeds/{id} */
                get {
                    requireRole(RoleName.REVIEWER, RoleName.SUPER_ADMIN) ?: return@get
                    val feed = feedService.getFeedById(call.parameters["id"]!!)
                        ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Feed not found"))
                    call.respond(HttpStatusCode.OK, feed)
                }

                /** PUT /feeds/{id} */
                put {
                    requireRole(RoleName.REVIEWER, RoleName.SUPER_ADMIN) ?: return@put
                    val feedId  = call.parameters["id"]!!
                    val request = call.receive<UpdateFeedRequest>()
                    val updated = feedService.updateFeed(feedId, request)
                        ?: return@put call.respond(HttpStatusCode.NotFound, mapOf("error" to "Feed not found"))
                    call.respond(HttpStatusCode.OK, updated)
                }

                /** DELETE /feeds/{id} (Super Admin only) */
                delete {
                    requireRole(RoleName.SUPER_ADMIN) ?: return@delete
                    val deleted = feedService.deleteFeed(call.parameters["id"]!!)
                    if (deleted) call.respond(HttpStatusCode.NoContent)
                    else call.respond(HttpStatusCode.NotFound, mapOf("error" to "Feed not found"))
                }
            }
        }
    }
}
