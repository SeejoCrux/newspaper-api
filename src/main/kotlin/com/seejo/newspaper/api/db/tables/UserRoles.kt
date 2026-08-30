package com.seejo.newspaper.api.db.tables

import org.jetbrains.exposed.sql.Table

/**
 * Join table assigning roles to users (many-to-many).
 */
object UserRoles : Table("user_roles") {
    val userId = uuid("user_id").references(Users.id)
    val roleId = integer("role_id").references(Roles.id)

    override val primaryKey = PrimaryKey(userId, roleId)
}
