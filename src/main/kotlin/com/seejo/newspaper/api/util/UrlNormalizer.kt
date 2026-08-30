package com.seejo.newspaper.api.util

import java.net.URI

/**
 * Normalises a URL for deduplication purposes.
 * - Lowercases scheme and host
 * - Removes trailing slashes from path
 * - Removes common tracking query parameters (utm_*, fbclid, gclid, etc.)
 * - Sorts remaining query parameters for canonical ordering
 */
object UrlNormalizer {

    private val TRACKING_PARAMS = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "fbclid", "gclid", "msclkid", "ref", "source", "_ga"
    )

    fun normalize(raw: String): String {
        return try {
            val uri = URI(raw.trim())
            val scheme = uri.scheme?.lowercase() ?: "https"
            val host   = uri.host?.lowercase() ?: return raw.trim().lowercase()
            val port   = if (uri.port == -1 || isDefaultPort(scheme, uri.port)) "" else ":${uri.port}"
            val path   = uri.path?.trimEnd('/') ?: ""

            val query = uri.rawQuery
                ?.split("&")
                ?.filter { param ->
                    val key = param.substringBefore("=").lowercase()
                    key !in TRACKING_PARAMS
                }
                ?.sorted()
                ?.joinToString("&")
                ?.let { if (it.isNotEmpty()) "?$it" else "" }
                ?: ""

            "$scheme://$host$port$path$query"
        } catch (_: Exception) {
            raw.trim().lowercase()
        }
    }

    private fun isDefaultPort(scheme: String, port: Int): Boolean =
        (scheme == "http" && port == 80) || (scheme == "https" && port == 443)
}
