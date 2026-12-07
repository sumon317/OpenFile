package com.example.core.database

/**
 * Pure helper for normalizing, deduplicating, and filtering Recent Search history items.
 */
object SearchHistoryHelper {

    const val MIN_QUERY_LENGTH = 2
    const val MAX_HISTORY_ENTRIES = 20
    const val DEFAULT_VISIBLE_LIMIT = 8

    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * Normalizes user input by trimming leading/trailing whitespace and collapsing internal runs
     * of whitespace into single spaces. Returns `null` if shorter than [MIN_QUERY_LENGTH].
     */
    fun normalizeForStorage(rawQuery: String): String? {
        val normalized = rawQuery.trim().replace(WHITESPACE_REGEX, " ")
        return if (normalized.length >= MIN_QUERY_LENGTH) normalized else null
    }

    /**
     * Filters and orders [history] suggestions for the active [currentQuery]:
     * - Empty query: returns the most recent entries (deduplicated case-insensitively).
     * - Non-empty query: prioritizes prefix matches, then substring matches, excluding exact
     *   case-insensitive duplicates of [currentQuery].
     */
    fun filterSuggestions(
        history: List<SearchQueryEntity>,
        currentQuery: String,
        limit: Int = DEFAULT_VISIBLE_LIMIT
    ): List<SearchQueryEntity> {
        if (history.isEmpty() || limit <= 0) return emptyList()

        val seenLower = HashSet<String>(history.size)
        val deduped = ArrayList<SearchQueryEntity>(history.size)
        for (item in history) {
            val key = item.query.trim().lowercase()
            if (key.isNotEmpty() && seenLower.add(key)) {
                deduped.add(item)
            }
        }

        val trimmedLower = currentQuery.trim().lowercase()
        if (trimmedLower.isEmpty()) {
            return deduped.take(limit)
        }

        val prefixMatches = ArrayList<SearchQueryEntity>()
        val containsMatches = ArrayList<SearchQueryEntity>()

        for (item in deduped) {
            val itemLower = item.query.trim().lowercase()
            if (itemLower == trimmedLower) continue
            when {
                itemLower.startsWith(trimmedLower) -> prefixMatches.add(item)
                itemLower.contains(trimmedLower) -> containsMatches.add(item)
            }
        }

        val combined = ArrayList<SearchQueryEntity>(minOf(limit, prefixMatches.size + containsMatches.size))
        for (item in prefixMatches) {
            if (combined.size >= limit) break
            combined.add(item)
        }
        for (item in containsMatches) {
            if (combined.size >= limit) break
            combined.add(item)
        }
        return combined
    }
}
