package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.Difficulty
import com.example.model.Ingredient
import com.example.model.Recipe
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

private val roomJson = Gson()
private val ingredientListType = object : TypeToken<List<Ingredient>>() {}.type
private val stringListType = object : TypeToken<List<String>>() {}.type

@Entity(tableName = "recipes")
data class RecipeEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val category: String = "Prato Principal",
    val authorId: String,
    val authorName: String,
    val authorUsername: String = "",
    val videoUrl: String?,
    val photoUrl: String?,
    val ingredientsSerialized: String, // Array JSON (com fallback retrocompatível para "id|name|qty|unit;...")
    val stepsSerialized: String,       // Array JSON (com fallback retrocompatível para "passo1||passo2")
    val durationMinutes: Int,
    val portions: Int,
    val difficulty: String,
    val curiosities: String?,
    val locationName: String?,
    val latitude: Double?,
    val longitude: Double?,
    val viewsCount: Int = 0,
    val likesCount: Int,
    val commentsCount: Int,
    val averageRating: Float,
    val ratingsCount: Int = 0,
    val isLiked: Boolean,
    val isFavorite: Boolean,
    val createdAt: Long
)

private fun deserializeIngredients(raw: String): List<Ingredient> {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return emptyList()
    if (trimmed.startsWith("[")) {
        runCatching {
            val parsed: List<Ingredient>? = roomJson.fromJson(trimmed, ingredientListType)
            if (parsed != null) return parsed
        }
    }
    // Fallback retrocompatível para linhas antigas em cache Room
    return trimmed.split(";").mapNotNull { item ->
        val parts = item.split("|")
        if (parts.size >= 2) {
            Ingredient(
                id = parts[0],
                name = parts[1],
                quantity = parts.getOrNull(2) ?: "",
                unit = parts.getOrNull(3) ?: ""
            )
        } else null
    }
}

private fun deserializeSteps(raw: String): List<String> {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return emptyList()
    if (trimmed.startsWith("[")) {
        runCatching {
            val parsed: List<String>? = roomJson.fromJson(trimmed, stringListType)
            if (parsed != null) return parsed
        }
    }
    return trimmed.split("||")
}

fun RecipeEntity.toDomain(): Recipe = Recipe(
    id = id,
    title = title,
    description = description,
    category = category.ifBlank { "Prato Principal" },
    authorId = authorId,
    authorName = authorName,
    authorUsername = authorUsername.ifBlank { authorId },
    videoUrl = videoUrl,
    photoUrl = photoUrl,
    ingredients = deserializeIngredients(ingredientsSerialized),
    steps = deserializeSteps(stepsSerialized),
    durationMinutes = durationMinutes,
    portions = portions,
    difficulty = runCatching { Difficulty.valueOf(difficulty) }.getOrDefault(Difficulty.MEDIUM),
    curiosities = curiosities,
    locationName = locationName,
    latitude = latitude,
    longitude = longitude,
    viewsCount = viewsCount,
    likesCount = likesCount,
    commentsCount = commentsCount,
    averageRating = averageRating,
    ratingsCount = ratingsCount,
    isLiked = isLiked,
    isFavorite = isFavorite,
    createdAt = createdAt
)

fun Recipe.toEntity(): RecipeEntity = RecipeEntity(
    id = id,
    title = title,
    description = description,
    category = category.ifBlank { "Prato Principal" },
    authorId = authorId,
    authorName = authorName,
    authorUsername = authorUsername.ifBlank { authorId },
    videoUrl = videoUrl,
    photoUrl = photoUrl,
    ingredientsSerialized = roomJson.toJson(ingredients),
    stepsSerialized = roomJson.toJson(steps),
    durationMinutes = durationMinutes,
    portions = portions,
    difficulty = difficulty.name,
    curiosities = curiosities,
    locationName = locationName,
    latitude = latitude,
    longitude = longitude,
    viewsCount = viewsCount,
    likesCount = likesCount,
    commentsCount = commentsCount,
    averageRating = averageRating,
    ratingsCount = ratingsCount,
    isLiked = isLiked,
    isFavorite = isFavorite,
    createdAt = createdAt
)
