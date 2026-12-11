package com.example.search

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.URLDecoder
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persiste o histórico de pesquisas recentes em SharedPreferences (formato URL-encoded
 * compatível tanto com Android runtime como com testes unitários JVM puros).
 */
@Singleton
class SearchHistoryStore(
    private val prefs: SharedPreferences
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    fun load(): List<RecentSearchItem> {
        val encoded = prefs.getString(KEY_RECENTS_ENCODED, null)
        if (!encoded.isNullOrBlank()) {
            return encoded.lines()
                .mapNotNull { line ->
                    val sep = line.indexOf('|')
                    if (sep <= 0) return@mapNotNull null
                    val targetName = line.substring(0, sep)
                    val query = runCatching {
                        URLDecoder.decode(line.substring(sep + 1), "UTF-8").trim()
                    }.getOrDefault("")
                    val target = SearchTarget.entries.firstOrNull { it.name == targetName }
                        ?: SearchTarget.RECIPES
                    if (query.isNotBlank()) RecentSearchItem(query = query, target = target) else null
                }
                .take(MAX_ITEMS)
        }
        return emptyList()
    }

    fun save(items: List<RecentSearchItem>) {
        val payload = items.take(MAX_ITEMS).joinToString("\n") { item ->
            val safeQuery = URLEncoder.encode(item.query.trim(), "UTF-8")
            "${item.target.name}|$safeQuery"
        }
        prefs.edit().putString(KEY_RECENTS_ENCODED, payload).apply()
    }

    companion object {
        private const val PREFS_NAME = "cooktok_search_history"
        private const val KEY_RECENTS_ENCODED = "recent_searches_v2"
        private const val MAX_ITEMS = 8
    }
}
