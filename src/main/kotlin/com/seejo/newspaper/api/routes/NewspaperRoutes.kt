package com.seejo.newspaper.api.routes

import com.seejo.newspaper.api.domain.models.DeleteNewspaperRequest
import com.seejo.newspaper.api.domain.models.RoleName
import com.seejo.newspaper.api.services.NewspaperService
import com.seejo.newspaper.api.util.FileStorage
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.io.File

fun Route.newspaperRoutes(newspaperService: NewspaperService) {

    // Public / Reader accessible endpoints
    route("/newspapers") {

        /** GET /newspapers — list all published newspapers */
        get {
            val page     = call.request.queryParameters["page"]?.toIntOrNull() ?: 0
            val pageSize = call.request.queryParameters["pageSize"]?.toIntOrNull()?.coerceIn(1, 100) ?: 20
            call.respond(HttpStatusCode.OK, newspaperService.listNewspapers(page, pageSize))
        }

        route("/{id}") {

            /** GET /newspapers/{id} — permalink / metadata */
            get {
                val newspaper = newspaperService.getNewspaper(call.parameters["id"]!!)
                    ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Newspaper not found"))
                call.respond(HttpStatusCode.OK, newspaper)
            }

            /** GET /newspapers/{id}/download — PDF file download or exception if deleted */
            get("/download") {
                val downloadInfo = newspaperService.getDownloadInfo(call.parameters["id"]!!)
                    ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "Newspaper not found"))

                if (downloadInfo.isDeleted) {
                    return@get call.respond(
                        HttpStatusCode.Gone,
                        mapOf(
                            "error" to "This newspaper has been deleted by an administrator",
                            "reason" to (downloadInfo.deletionReason ?: "No reason provided"),
                            "deletedAt" to (downloadInfo.deletedAt ?: "")
                        )
                    )
                }

                val absPath = FileStorage.absolutePath(downloadInfo.pdfStoragePath)
                val file = File(absPath.toString())
                if (!file.exists()) {
                    return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "PDF file missing on server"))
                }

                call.response.header(
                    HttpHeaders.ContentDisposition,
                    ContentDisposition.Attachment.withParameter(
                        ContentDisposition.Parameters.FileName,
                        "newspaper-issue-${downloadInfo.issueNumber}.pdf"
                    ).toString()
                )
                call.respondFile(file)
            }

            /** DELETE /newspapers/{id} — soft-delete with mandatory reason (SUPER_ADMIN only) */
            authenticate("jwt-auth") {
                delete {
                    val principal = requireRole(RoleName.SUPER_ADMIN) ?: return@delete
                    val body = runCatching { call.receive<DeleteNewspaperRequest>() }.getOrNull()
                    if (body == null || body.reason.isBlank()) {
                        return@delete call.respond(
                            HttpStatusCode.BadRequest,
                            mapOf("error" to "A non-blank 'reason' is required to delete a Newspaper")
                        )
                    }

                    val success = newspaperService.deleteNewspaper(
                        newspaperId = call.parameters["id"]!!,
                        deletedByUserId = principal.userId,
                        reason = body.reason
                    )

                    if (success) {
                        call.respond(HttpStatusCode.OK, mapOf("status" to "DELETED", "reason" to body.reason))
                    } else {
                        call.respond(HttpStatusCode.NotFound, mapOf("error" to "Newspaper not found"))
                    }
                }
            }
        }
    }
}
