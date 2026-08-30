package com.seejo.newspaper.api.util

object TagNormalizer {

    private val nonAlphaNumRegex = Regex("[^a-z0-9]+")
    private val multipleUnderscores = Regex("_+")

    /**
     * Normalizes a raw tag string into a clean lowercase snake_case identifier.
     * Examples:
     *   "Tech News!" -> "tech_news"
     *   "AI & ML" -> "ai_ml"
     *   "  Breaking-News  " -> "breaking_news"
     *   "__custom__tag__" -> "custom_tag"
     */
    fun normalize(raw: String): String {
        return raw.trim()
            .lowercase()
            .replace(nonAlphaNumRegex, "_")
            .replace(multipleUnderscores, "_")
            .trim('_')
            .take(100)
    }

    /**
     * Normalizes a collection of raw tag strings, filtering out blanks and deduplicating.
     */
    fun normalizeAll(rawTags: Collection<String>): List<String> {
        return rawTags
            .map { normalize(it) }
            .filter { it.isNotBlank() }
            .distinct()
    }
}
