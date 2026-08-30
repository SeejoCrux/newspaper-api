package com.seejo.newspaper.api.routes

import com.seejo.newspaper.api.domain.models.*
import com.seejo.newspaper.api.services.ScoopService
import com.seejo.newspaper.api.services.ScoopService.ModResult
import com.seejo.newspaper.api.services.ScoopService.ScoopResult
import io.ktor.http.*
import io.ktor.http.content.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.scoopRoutes(scoopService: ScoopService) {

    authenticate("jwt-auth") {
        route("/scoops") {

            /**
             * POST /scoops
             * Submit a WEB_LINK or REACTION Scoop (Reader+).
             */
            post {
                val principal = requireRole(RoleName.READER, RoleName.REVIEWER, RoleName.SUPER_ADMIN) ?: return@post
                val request = call.receive<SubmitScoopRequest>()
                when (val result = scoopService.submitScoop(request, principal.userId)) {
                    is ScoopResult.Created   -> call.respond(HttpStatusCode.Created, mapOf("scoopId" to result.scoopId))
                    is ScoopResult.Duplicate -> call.respond(HttpStatusCode.Conflict, mapOf(
                        "error"           to "DUPLICATE_URL",
                        "message"         to "This URL has already been submitted",
                        "existingScoopId" to result.existingScoopId
                    ))
                    is ScoopResult.InvalidType -> call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid type '${result.type}'"))
                    is ScoopResult.Error       -> call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.message))
                }
            }

            /**
             * POST /scoops/image  (multipart/form-data)
             * Form fields: description (text), credit (optional text), file (binary image part)
             */
            post("/image") {
                val principal = requireRole(RoleName.READER, RoleName.REVIEWER, RoleName.SUPER_ADMIN) ?: return@post
                val multipart = call.receiveMultipart()
                var description = ""
                var credit: String? = null
                var fileName = "upload.bin"
                var fileBytes: ByteArray? = null

                multipart.forEachPart { part ->
                    when (part) {
                        is PartData.FormItem -> when (part.name) {
                            "description" -> description = part.value
                            "credit"      -> credit = part.value.takeIf { it.isNotBlank() }
                        }
                        is PartData.FileItem -> if (part.name == "file") {
                            fileName  = part.originalFileName ?: "upload.bin"
                            fileBytes = part.streamProvider().readBytes()
                        }
                        else -> Unit
                    }
                    part.dispose()
                }

                val bytes = fileBytes
                    ?: return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing 'file' field"))

                when (val result = scoopService.submitImageScoop(description, credit, principal.userId, fileName, bytes)) {
                    is ScoopResult.Created -> call.respond(HttpStatusCode.Created, mapOf("scoopId" to result.scoopId))
                    else -> call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "Upload failed"))
                }
            }

            /**
             * GET /scoops?status=PENDING&type=WEB_LINK&page=0&pageSize=20  (Reviewer+)
             */
            get {
                val principal = requireRole(RoleName.REVIEWER, RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@get
                val status   = call.request.queryParameters["status"]
                val type     = call.request.queryParameters["type"]
                val page     = call.request.queryParameters["page"]?.toIntOrNull() ?: 0
                val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull()?.coerceIn(1, 100) ?: 20
                call.respond(HttpStatusCode.OK, scoopService.listScoops(status, type, page, pageSize, principal.userId))
            }

            route("/{id}") {

                /** GET /scoops/{id} (Reviewer+) */
                get {
                    val principal = requireRole(RoleName.REVIEWER, RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@get
                    val scoop = scoopService.getScoopById(call.parameters["id"]!!, principal.userId)
                        ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Scoop not found"))
                    call.respond(HttpStatusCode.OK, scoop)
                }

                /**
                 * POST /scoops/{id}/like
                 * Idempotently likes an APPROVED scoop (Reader+).
                 */
                post("/like") {
                    val principal = requireRole(RoleName.READER, RoleName.REVIEWER, RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@post
                    when (val r = scoopService.likeScoop(call.parameters["id"]!!, principal.userId)) {
                        is ScoopService.LikeResult.Success  -> call.respond(HttpStatusCode.OK, LikeResponse(liked = r.liked, likeCount = r.likeCount))
                        is ScoopService.LikeResult.NotFound -> call.respond(HttpStatusCode.NotFound, mapOf("error" to "Scoop not found or not approved"))
                    }
                }

                /**
                 * DELETE /scoops/{id}/like
                 * Idempotently removes a like from an APPROVED scoop (Reader+).
                 */
                delete("/like") {
                    val principal = requireRole(RoleName.READER, RoleName.REVIEWER, RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@delete
                    when (val r = scoopService.unlikeScoop(call.parameters["id"]!!, principal.userId)) {
                        is ScoopService.LikeResult.Success  -> call.respond(HttpStatusCode.OK, LikeResponse(liked = r.liked, likeCount = r.likeCount))
                        is ScoopService.LikeResult.NotFound -> call.respond(HttpStatusCode.NotFound, mapOf("error" to "Scoop not found or not approved"))
                    }
                }

                /** POST /scoops/{id}/claim — PENDING → IN_REVIEW (Reviewer+) */
                post("/claim") {
                    val principal = requireRole(RoleName.REVIEWER, RoleName.SUPER_ADMIN) ?: return@post
                    when (val r = scoopService.claimScoop(call.parameters["id"]!!, principal.userId)) {
                        is ModResult.Ok         -> call.respond(HttpStatusCode.OK, mapOf("status" to "IN_REVIEW"))
                        is ModResult.NotFound   -> call.respond(HttpStatusCode.NotFound, mapOf("error" to "Scoop not found"))
                        is ModResult.WrongState -> call.respond(HttpStatusCode.Conflict, mapOf("error" to r.message))
                        is ModResult.Forbidden  -> call.respond(HttpStatusCode.Forbidden, mapOf("error" to r.message))
                    }
                }

                /**
                 * POST /scoops/{id}/approve — IN_REVIEW → APPROVED (Reviewer+)
                 * Body: { "notes": "...", "tags": ["tech_news", "ai"] }
                 */
                post("/approve") {
                    val principal = requireRole(RoleName.REVIEWER, RoleName.SUPER_ADMIN) ?: return@post
                    val body = runCatching { call.receive<ReviewDecisionRequest>() }.getOrDefault(ReviewDecisionRequest())
                    when (val r = scoopService.approveScoop(call.parameters["id"]!!, principal.userId, body.notes, body.tags)) {
                        is ModResult.Ok         -> call.respond(HttpStatusCode.OK, mapOf("status" to "APPROVED"))
                        is ModResult.NotFound   -> call.respond(HttpStatusCode.NotFound, mapOf("error" to "Scoop not found"))
                        is ModResult.WrongState -> call.respond(HttpStatusCode.BadRequest, mapOf("error" to r.message))
                        is ModResult.Forbidden  -> call.respond(HttpStatusCode.Forbidden, mapOf("error" to r.message))
                    }
                }

                /** POST /scoops/{id}/reject — IN_REVIEW → REJECTED (Reviewer+) */
                post("/reject") {
                    val principal = requireRole(RoleName.REVIEWER, RoleName.SUPER_ADMIN) ?: return@post
                    val body = runCatching { call.receive<ReviewDecisionRequest>() }.getOrDefault(ReviewDecisionRequest())
                    when (val r = scoopService.rejectScoop(call.parameters["id"]!!, principal.userId, body.notes)) {
                        is ModResult.Ok         -> call.respond(HttpStatusCode.OK, mapOf("status" to "REJECTED"))
                        is ModResult.NotFound   -> call.respond(HttpStatusCode.NotFound, mapOf("error" to "Scoop not found"))
                        is ModResult.WrongState -> call.respond(HttpStatusCode.Conflict, mapOf("error" to r.message))
                        is ModResult.Forbidden  -> call.respond(HttpStatusCode.Forbidden, mapOf("error" to r.message))
                    }
                }

                /** GET /scoops/{id}/submitters — list users who submitted this URL (Reviewer+) */
                get("/submitters") {
                    requireRole(RoleName.REVIEWER, RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@get
                    val submitters = scoopService.getSubmitters(call.parameters["id"]!!)
                    call.respond(HttpStatusCode.OK, submitters)
                }

                /**
                 * POST /scoops/{id}/override
                 * Directly overrides the status of any scoop (including already-decided ones).
                 * Requires the caller to hold BOTH REVIEWER and ADMIN roles.
                 * Body: { "status": "APPROVED" | "REJECTED", "notes": "...", "tags": ["..."] }
                 */
                post("/override") {
                    val principal = requireAllRoles(RoleName.REVIEWER, RoleName.ADMIN) ?: return@post
                    val body = call.receive<OverrideScoopRequest>()
                    val newStatus = runCatching { ScoopStatus.valueOf(body.status.uppercase()) }.getOrElse {
                        return@post call.respond(
                            HttpStatusCode.BadRequest,
                            mapOf("error" to "Invalid status '${body.status}'. Must be APPROVED or REJECTED.")
                        )
                    }
                    when (val r = scoopService.overrideScoop(call.parameters["id"]!!, principal.userId, newStatus, body.notes, body.tags)) {
                        is ModResult.Ok         -> call.respond(HttpStatusCode.OK, mapOf<String, String>("status" to newStatus.name))
                        is ModResult.NotFound   -> call.respond(HttpStatusCode.NotFound, mapOf<String, String>("error" to "Scoop not found"))
                        is ModResult.WrongState -> call.respond(HttpStatusCode.BadRequest, mapOf<String, String>("error" to r.message))
                        is ModResult.Forbidden  -> call.respond(HttpStatusCode.Forbidden, mapOf<String, String>("error" to r.message))
                    }
                }

                route("/tags") {

                    /** PUT /scoops/{id}/tags — replace full tag set (ADMIN+) */
                    put {
                        requireRole(RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@put
                        val body = call.receive<UpdateTagsRequest>()
                        when (val r = scoopService.updateScoopTags(call.parameters["id"]!!, body.tags)) {
                            is ModResult.Ok         -> call.respond(HttpStatusCode.OK, mapOf("status" to "TAGS_UPDATED"))
                            is ModResult.NotFound   -> call.respond(HttpStatusCode.NotFound, mapOf("error" to "Scoop not found"))
                            is ModResult.WrongState -> call.respond(HttpStatusCode.BadRequest, mapOf("error" to r.message))
                            is ModResult.Forbidden  -> call.respond(HttpStatusCode.Forbidden, mapOf("error" to r.message))
                        }
                    }

                    /** POST /scoops/{id}/tags — append tags (ADMIN+) */
                    post {
                        requireRole(RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@post
                        val body = call.receive<UpdateTagsRequest>()
                        when (val r = scoopService.addScoopTags(call.parameters["id"]!!, body.tags)) {
                            is ModResult.Ok         -> call.respond(HttpStatusCode.OK, mapOf("status" to "TAGS_ADDED"))
                            is ModResult.NotFound   -> call.respond(HttpStatusCode.NotFound, mapOf("error" to "Scoop not found"))
                            is ModResult.WrongState -> call.respond(HttpStatusCode.BadRequest, mapOf("error" to r.message))
                            is ModResult.Forbidden  -> call.respond(HttpStatusCode.Forbidden, mapOf("error" to r.message))
                        }
                    }

                    /** DELETE /scoops/{id}/tags/{tag} — remove a tag (ADMIN+) */
                    delete("/{tag}") {
                        requireRole(RoleName.ADMIN, RoleName.SUPER_ADMIN) ?: return@delete
                        val tag = call.parameters["tag"]!!
                        when (val r = scoopService.removeScoopTag(call.parameters["id"]!!, tag)) {
                            is ModResult.Ok         -> call.respond(HttpStatusCode.OK, mapOf("status" to "TAG_REMOVED"))
                            is ModResult.NotFound   -> call.respond(HttpStatusCode.NotFound, mapOf("error" to "Tag or scoop not found"))
                            is ModResult.WrongState -> call.respond(HttpStatusCode.BadRequest, mapOf("error" to r.message))
                            is ModResult.Forbidden  -> call.respond(HttpStatusCode.Forbidden, mapOf("error" to r.message))
                        }
                    }
                }
            }
        }
    }
}
