package com.seejo.newspaper.api.services

import com.seejo.newspaper.api.db.DatabaseFactory.dbQuery
import com.seejo.newspaper.api.db.tables.Roles
import com.seejo.newspaper.api.db.tables.UserRoles
import com.seejo.newspaper.api.db.tables.Users
import com.seejo.newspaper.api.domain.models.RoleName
import com.seejo.newspaper.api.domain.models.UserProfile
import com.seejo.newspaper.api.domain.models.UserSummary
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.util.UUID

class UserService {

    suspend fun getProfile(userId: String): UserProfile? = dbQuery {
        val uid = UUID.fromString(userId)
        val row = Users.selectAll().where { Users.id eq uid }.firstOrNull() ?: return@dbQuery null
        UserProfile(
            id          = row[Users.id].toString(),
            email       = row[Users.email],
            displayName = row[Users.displayName],
            avatarUrl   = row[Users.avatarUrl],
            roles       = userRoles(uid),
            createdAt   = row[Users.createdAt].toString()
        )
    }

    suspend fun listUsers(): List<UserSummary> = dbQuery {
        Users.selectAll().map { row ->
            val uid = row[Users.id]
            UserSummary(
                id          = uid.toString(),
                email       = row[Users.email],
                displayName = row[Users.displayName],
                avatarUrl   = row[Users.avatarUrl],
                roles       = userRoles(uid)
            )
        }
    }

    suspend fun getUserById(userId: String): UserSummary? = dbQuery {
        val uid = UUID.fromString(userId)
        val row = Users.selectAll().where { Users.id eq uid }.firstOrNull() ?: return@dbQuery null
        UserSummary(
            id          = row[Users.id].toString(),
            email       = row[Users.email],
            displayName = row[Users.displayName],
            avatarUrl   = row[Users.avatarUrl],
            roles       = userRoles(uid)
        )
    }

    suspend fun assignRole(userId: String, roleName: String): Boolean = dbQuery {
        val uid = UUID.fromString(userId)
        val role = RoleName.entries.find { it.name.equals(roleName, ignoreCase = true) }
            ?: return@dbQuery false
        val roleRow = Roles.selectAll().where { Roles.name eq role.name }.firstOrNull()
            ?: return@dbQuery false
        UserRoles.insertIgnore {
            it[UserRoles.userId] = uid
            it[UserRoles.roleId] = roleRow[Roles.id]
        }
        true
    }

    suspend fun removeRole(userId: String, roleName: String): Boolean = dbQuery {
        val uid = UUID.fromString(userId)
        val role = RoleName.entries.find { it.name.equals(roleName, ignoreCase = true) }
            ?: return@dbQuery false
        val roleRow = Roles.selectAll().where { Roles.name eq role.name }.firstOrNull()
            ?: return@dbQuery false
        val deleted = UserRoles.deleteWhere {
            (UserRoles.userId eq uid) and (UserRoles.roleId eq roleRow[Roles.id])
        }
        deleted > 0
    }

    private fun userRoles(uid: UUID): List<String> =
        (UserRoles innerJoin Roles)
            .select(Roles.name)
            .where { UserRoles.userId eq uid }
            .map { it[Roles.name] }
}
