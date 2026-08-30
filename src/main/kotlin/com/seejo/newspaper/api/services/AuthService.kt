package com.seejo.newspaper.api.services

import com.seejo.newspaper.api.config.AppConfig
import com.seejo.newspaper.api.db.DatabaseFactory.dbQuery
import com.seejo.newspaper.api.db.tables.Roles
import com.seejo.newspaper.api.db.tables.UserRoles
import com.seejo.newspaper.api.db.tables.Users
import com.seejo.newspaper.api.domain.models.AuthPrincipal
import com.seejo.newspaper.api.domain.models.AuthTokenResponse
import com.seejo.newspaper.api.domain.models.RoleName
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.http.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.OffsetDateTime
import java.util.*

/** Handles Google OAuth callback, user upsert, role bootstrap, and JWT issuance. */
class AuthService(private val httpClient: HttpClient) {

    private val log = LoggerFactory.getLogger(AuthService::class.java)
    private val json = Json { ignoreUnknownKeys = true }

    private val signingKey by lazy {
        Keys.hmacShaKeyFor(AppConfig.jwtSecret.toByteArray(Charsets.UTF_8))
    }

    // ─── Google OAuth ─────────────────────────────────────────────────────────

    fun buildGoogleAuthUrl(): String {
        val params = Parameters.build {
            append("client_id", AppConfig.googleClientId)
            append("redirect_uri", AppConfig.googleRedirectUri)
            append("response_type", "code")
            append("scope", "openid email profile")
            append("access_type", "online")
        }
        return "https://accounts.google.com/o/oauth2/v2/auth?${params.formUrlEncode()}"
    }

    /** Exchanges the OAuth code for an ID token, upserts the user, and issues a JWT. */
    suspend fun handleGoogleCallback(code: String): AuthTokenResponse {
        val idToken = exchangeCodeForIdToken(code)
        val googleUser = decodeIdTokenClaims(idToken)
        val (userId, roles) = dbQuery { upsertUser(googleUser) }
        return issueJwt(userId, googleUser.email, roles)
    }

    private suspend fun exchangeCodeForIdToken(code: String): String {
        @Serializable data class TokenResponse(
            val id_token: String? = null,
            val access_token: String? = null,
            val error: String? = null
        )
        val response: TokenResponse = httpClient.post("https://oauth2.googleapis.com/token") {
            setBody(FormDataContent(Parameters.build {
                append("code", code)
                append("client_id", AppConfig.googleClientId)
                append("client_secret", AppConfig.googleClientSecret)
                append("redirect_uri", AppConfig.googleRedirectUri)
                append("grant_type", "authorization_code")
            }))
        }.body()
        return response.id_token ?: error("Google token exchange failed: ${response.error}")
    }

    private fun decodeIdTokenClaims(idToken: String): GoogleUserClaims {
        val payload = idToken.split(".").getOrElse(1) { error("Invalid ID token format") }
        val decoded = String(Base64.getUrlDecoder().decode(addPadding(payload)))
        val obj = json.parseToJsonElement(decoded) as JsonObject
        return GoogleUserClaims(
            sub     = obj["sub"]!!.jsonPrimitive.content,
            email   = obj["email"]!!.jsonPrimitive.content,
            name    = obj["name"]?.jsonPrimitive?.content ?: "",
            picture = obj["picture"]?.jsonPrimitive?.content
        )
    }

    private fun addPadding(base64: String): String {
        val rem = base64.length % 4
        return if (rem == 0) base64 else base64 + "=".repeat(4 - rem)
    }

    // ─── User upsert ──────────────────────────────────────────────────────────

    private fun upsertUser(claims: GoogleUserClaims): Pair<String, List<String>> {
        val now = OffsetDateTime.now()
        val existing = Users.selectAll().where { Users.googleId eq claims.sub }.firstOrNull()
        val userId: UUID

        if (existing == null) {
            userId = UUID.randomUUID()
            Users.insert {
                it[id]          = userId
                it[googleId]    = claims.sub
                it[email]       = claims.email
                it[displayName] = claims.name
                it[avatarUrl]   = claims.picture
                it[createdAt]   = now
                it[updatedAt]   = now
            }
            assignBootstrapRoles(userId, claims.email)
            log.info("New user registered: {} ({})", claims.email, userId)
        } else {
            userId = existing[Users.id]
            Users.update({ Users.id eq userId }) {
                it[displayName] = claims.name
                it[avatarUrl]   = claims.picture
                it[updatedAt]   = now
            }
        }

        val roles = (UserRoles innerJoin Roles)
            .select(Roles.name)
            .where { UserRoles.userId eq userId }
            .map { it[Roles.name] }

        return userId.toString() to roles
    }

    private fun assignBootstrapRoles(userId: UUID, email: String) {
        val rolesToAssign = if (email.equals(AppConfig.superAdminEmail, ignoreCase = true)) {
            listOf(RoleName.READER, RoleName.REVIEWER, RoleName.SUPER_ADMIN)
        } else {
            listOf(RoleName.READER)
        }
        rolesToAssign.forEach { roleName ->
            val roleRow = Roles.selectAll().where { Roles.name eq roleName.name }.firstOrNull()
                ?: error("Role ${roleName.name} not found — check Flyway seed migration V8")
            UserRoles.insertIgnore {
                it[UserRoles.userId] = userId
                it[UserRoles.roleId] = roleRow[Roles.id]
            }
        }
    }

    // ─── JWT ──────────────────────────────────────────────────────────────────

    private fun issueJwt(userId: String, email: String, roles: List<String>): AuthTokenResponse {
        val expiryMs = AppConfig.jwtExpiryHours * 3_600_000L
        val now = Instant.now()
        val token = Jwts.builder()
            .subject(userId)
            .issuer(AppConfig.jwtIssuer)
            .audience().add(AppConfig.jwtAudience).and()
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusMillis(expiryMs)))
            .claim("email", email)
            .claim("roles", roles)
            .signWith(signingKey)
            .compact()
        return AuthTokenResponse(accessToken = token, expiresInSeconds = expiryMs / 1000)
    }

    fun validateToken(token: String): AuthPrincipal? = runCatching {
        val claims = Jwts.parser()
            .verifyWith(signingKey)
            .build()
            .parseSignedClaims(token)
            .payload
        @Suppress("UNCHECKED_CAST")
        val roles = (claims["roles"] as? List<*>)?.map { it.toString() } ?: emptyList()
        AuthPrincipal(
            userId = claims.subject,
            email  = claims["email"] as String,
            roles  = roles
        )
    }.getOrNull()

    private data class GoogleUserClaims(
        val sub: String, val email: String, val name: String, val picture: String?
    )
}
