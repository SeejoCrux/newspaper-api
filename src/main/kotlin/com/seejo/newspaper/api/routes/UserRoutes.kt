package com.seejo.newspaper.api.routes

import com.seejo.newspaper.api.domain.models.RoleName
import com.seejo.newspaper.api.services.UserService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable

fun Route.userRoutes(userService: UserService) {

    authenticate("jwt-auth") {
        route("/users") {

            /** GET /users — list all users (Super Admin only) */
            get {
                requireRole(RoleName.SUPER_ADMIN) ?: return@get
                call.respond(HttpStatusCode.OK, userService.listUsers())
            }

            route("/{id}") {

                /** GET /users/{id} — get user by ID (Super Admin only) */
                get {
                    requireRole(RoleName.SUPER_ADMIN) ?: return@get
                    val userId = call.parameters["id"]!!
                    val user = userService.getUserById(userId)
                        ?: return@get call.respond(HttpStatusCode.NotFound, mapOf("error" to "User not found"))
                    call.respond(HttpStatusCode.OK, user)
                }

                route("/roles") {

                    /** POST /users/{id}/roles  body: { "role": "REVIEWER" } */
                    post {
                        requireRole(RoleName.SUPER_ADMIN) ?: return@post
                        val userId = call.parameters["id"]!!
                        val body = call.receive<RoleAssignRequest>()
                        val ok = userService.assignRole(userId, body.role)
                        if (ok) call.respond(HttpStatusCode.OK, mapOf("assigned" to body.role))
                        else call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid role or user not found"))
                    }

                    /** DELETE /users/{id}/roles/{role} */
                    delete("/{role}") {
                        requireRole(RoleName.SUPER_ADMIN) ?: return@delete
                        val userId = call.parameters["id"]!!
                        val role   = call.parameters["role"]!!
                        val ok = userService.removeRole(userId, role)
                        if (ok) call.respond(HttpStatusCode.OK, mapOf("removed" to role))
                        else call.respond(HttpStatusCode.NotFound, mapOf("error" to "Role assignment not found"))
                    }
                }
            }
        }
    }
}

@Serializable
private data class RoleAssignRequest(val role: String)
