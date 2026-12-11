package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.FavoriteList
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

private val favJson = Gson()
private val favIdsListType = object : TypeToken<List<String>>() {}.type

@Entity(tableName = "favorite_lists")
data class FavoriteListEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val recipeIdsSerialized: String
)

private fun deserializeRecipeIds(raw: String): List<String> {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return emptyList()
    if (trimmed.startsWith("[")) {
        runCatching {
            val parsed: List<String>? = favJson.fromJson(trimmed, favIdsListType)
            if (parsed != null) return parsed.filter { it.isNotBlank() }
        }
    }
    return trimmed.split(",").filter { it.isNotBlank() }
}

fun FavoriteListEntity.toDomain(): FavoriteList = FavoriteList(
    id = id,
    name = name,
    recipeIds = deserializeRecipeIds(recipeIdsSerialized)
)

fun FavoriteList.toEntity(userId: String): FavoriteListEntity = FavoriteListEntity(
    id = id,
    userId = userId,
    name = name,
    recipeIdsSerialized = favJson.toJson(recipeIds)
)
