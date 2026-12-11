package com.example.search

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persiste o histórico de pesquisas recentes em SharedPreferences para que sobreviva
 * ao reinício da aplicação e comece vazio quando o utilizador ainda não pesquisou nada.
 */
@Singleton
class SearchHistoryStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<RecentSearchItem> {
        val raw = prefs.getString(KEY_RECENTS_JSON, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val query = obj.optString("query").trim()
                    val targetName = obj.optString("target")
                    val target = SearchTarget.entries.firstOrNull { it.name == targetName }
                        ?: SearchTarget.RECIPES
                    if (query.isNotBlank()) {
                        add(RecentSearchItem(query = query, target = target))
                    }
                }
            }.take(MAX_ITEMS)
        }.getOrDefault(emptyList())
    }

    fun save(items: List<RecentSearchItem>) {
        val array = JSONArray()
        items.take(MAX_ITEMS).forEach { item ->
            val obj = JSONObject()
                .put("query", item.query)
                .put("target", item.target.name)
            array.put(obj)
        }
        prefs.edit().putString(KEY_RECENTS_JSON, array.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "cooktok_search_history"
        private const val KEY_RECENTS_JSON = "recent_searches_json"
        private const val MAX_ITEMS = 8
    }
}
