package com.seejo.newspaper.api.config

import io.github.cdimascio.dotenv.dotenv

/**
 * Centralised application configuration loaded from a .env file (or real environment variables).
 * All access is via [AppConfig] singleton. Fail fast on startup if required keys are missing.
 */
object AppConfig {

    private val env = dotenv {
        ignoreIfMissing = true  // in production, real env vars take precedence
        systemProperties = true
    }

    private fun required(key: String): String =
        env[key] ?: error("Required environment variable '$key' is not set")

    private fun optional(key: String, default: String): String =
        try { env[key] ?: default } catch (_: Exception) { default }

    // ─── Server ─────────────────────────────────────────────────────────────
    val port: Int get() = optional("PORT", "8080").toInt()
    val baseUrl: String get() = optional("BASE_URL", "http://localhost:${port}")

    // ─── Google OAuth ────────────────────────────────────────────────────────
    val googleClientId: String get() = required("GOOGLE_CLIENT_ID")
    val googleClientSecret: String get() = required("GOOGLE_CLIENT_SECRET")
    val googleRedirectUri: String get() = "$baseUrl/auth/google/callback"

    // ─── JWT ─────────────────────────────────────────────────────────────────
    val jwtSecret: String get() = required("JWT_SECRET")
    val jwtIssuer: String get() = optional("JWT_ISSUER", "newspaper-api")
    val jwtAudience: String get() = optional("JWT_AUDIENCE", "newspaper-api-users")
    val jwtExpiryHours: Long get() = optional("JWT_EXPIRY_HOURS", "72").toLong()

    // ─── Super Admin & Publishing ──────────────────────────────────────────
    val superAdminEmail: String get() = required("SUPER_ADMIN_EMAIL")
    val randomPageTitle: String get() = optional("RANDOM_PAGE_TITLE", "Editor's Serendipity")

    // ─── File Storage ─────────────────────────────────────────────────────────
    val pathStorage: String get() = required("PATH_STORAGE")

    // ─── Database ─────────────────────────────────────────────────────────────
    val pgHostname: String get() = required("PGHOSTNAME")
    val pgDatabase: String get() = required("PGDATABASE")
    val pgUsername: String get() = required("PGUSERNAME")
    val pgPassword: String get() = required("PGPASSWORD")
    val pgPort: Int get() = optional("PGPORT", "5432").toInt()

    val jdbcUrl: String
        get() = "jdbc:postgresql://$pgHostname:$pgPort/$pgDatabase"

    // ─── Feed polling ─────────────────────────────────────────────────────────
    val defaultFeedPollIntervalSeconds: Long get() = optional("DEFAULT_FEED_POLL_INTERVAL_SECONDS", "900").toLong()
}
