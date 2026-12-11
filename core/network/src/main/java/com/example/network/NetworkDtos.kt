package com.example.network

import com.example.model.Comment
import com.example.model.Difficulty
import com.example.model.DirectMessage
import com.example.model.FavoriteList
import com.example.model.Ingredient
import com.example.model.Recipe
import com.example.model.User
import com.example.model.UserDashboardStats

data class IngredientDto(
    val id: String,
    val name: String,
    val quantity: String = "",
    val unit: String = ""
)

data class RecipeDto(
    val id: String,
    val title: String,
    val description: String,
    val category: String = "Prato Principal",
    val authorId: String,
    val authorName: String,
    val authorUsername: String = "",
    val videoUrl: String? = null,
    val photoUrl: String? = null,
    val ingredients: List<IngredientDto> = emptyList(),
    val steps: List<String> = emptyList(),
    val durationMinutes: Int = 0,
    val portions: Int = 1,
    val difficulty: String = "MEDIUM",
    val curiosities: String? = null,
    val locationName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val viewsCount: Int = 0,
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val averageRating: Float = 0f,
    val ratingsCount: Int = 0,
    val isLiked: Boolean = false,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class UserDto(
    val id: String,
    val username: String,
    val displayName: String,
    val bio: String = "",
    val avatarUrl: String? = null,
    val preferredCategories: List<String> = emptyList(),
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val isFollowing: Boolean = false
)

data class AuthRequestDto(
    val username: String,
    val password: String,
    val displayName: String? = null,
    val bio: String? = null,
    val preferredCategories: List<String>? = null
)

data class AuthResponseDto(
    val token: String,
    val user: UserDto
)

data class UpdateUserProfileRequestDto(
    val displayName: String,
    val username: String,
    val bio: String,
    val avatarUrl: String? = null,
    val preferredCategories: List<String>? = null
)

data class FollowRequestDto(
    val targetUserId: String
)

data class LikeRequestDto(
    val userId: String
)

data class LikeResponseDto(
    val recipeId: String,
    val isLiked: Boolean,
    val likesCount: Int
)

data class RatingRequestDto(
    val userId: String,
    val stars: Int
)

data class RatingResponseDto(
    val recipeId: String,
    val userRating: Int,
    val averageRating: Float,
    val ratingsCount: Int
)

data class FavoriteListDto(
    val id: String,
    val userId: String? = null,
    val name: String,
    val recipeIds: List<String> = emptyList()
)

data class CreateFavoriteListRequestDto(
    val name: String
)

data class AddRecipeToListRequestDto(
    val recipeId: String
)

data class DirectMessageDto(
    val id: String = "",
    val senderId: String,
    val senderName: String,
    val senderUsername: String = "",
    val recipientId: String,
    val recipeId: String? = null,
    val recipeTitle: String? = null,
    val text: String = "",
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class UserDashboardStatsDto(
    val totalViews: Int = 0,
    val totalLikes: Int = 0,
    val totalComments: Int = 0,
    val averageRating: Float = 0f,
    val ratingsHistogram: Map<String, Int> = emptyMap(),
    val degraded: Boolean = false
)

data class CommentDto(
    val id: String = "",
    val recipeId: String,
    val authorId: String,
    val authorName: String,
    val authorUsername: String = "",
    val authorAvatarUrl: String? = null,
    val text: String,
    val rating: Int? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class InventorySearchRequestDto(
    val query: String? = null,
    val ingredients: List<String> = emptyList(),
    val maxDurationMinutes: Int? = null,
    val difficulties: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
    val sortBy: String = "recent"
)

data class MediaUploadResponseDto(
    val id: String,
    val url: String,
    val mimeType: String,
    val sizeBytes: Long
)

// Mapeadores DTO -> Domain (:core:model)
fun IngredientDto.toDomain(): Ingredient = Ingredient(
    id = id,
    name = name,
    quantity = quantity,
    unit = unit
)

fun Ingredient.toDto(): IngredientDto = IngredientDto(
    id = id,
    name = name,
    quantity = quantity,
    unit = unit
)

fun RecipeDto.toDomain(): Recipe = Recipe(
    id = id,
    title = title,
    description = description,
    category = category.ifBlank { "Prato Principal" },
    authorId = authorId,
    authorName = authorName,
    authorUsername = authorUsername.ifBlank { authorId },
    videoUrl = NetworkConfig.resolveMediaUrl(videoUrl),
    photoUrl = NetworkConfig.resolveMediaUrl(photoUrl),
    ingredients = ingredients.map { it.toDomain() },
    steps = steps,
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

fun Recipe.toDto(): RecipeDto = RecipeDto(
    id = id,
    title = title,
    description = description,
    category = category,
    authorId = authorId,
    authorName = authorName,
    authorUsername = authorUsername,
    videoUrl = videoUrl,
    photoUrl = photoUrl,
    ingredients = ingredients.map { it.toDto() },
    steps = steps,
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

fun UserDto.toDomain(): User = User(
    id = id,
    username = username,
    displayName = displayName,
    bio = bio,
    avatarUrl = NetworkConfig.resolveMediaUrl(avatarUrl),
    preferredCategories = preferredCategories,
    followersCount = followersCount,
    followingCount = followingCount,
    isFollowing = isFollowing
)

fun FavoriteListDto.toDomain(): FavoriteList = FavoriteList(
    id = id,
    name = name,
    recipeIds = recipeIds
)

fun DirectMessageDto.toDomain(): DirectMessage = DirectMessage(
    id = id,
    senderId = senderId,
    senderName = senderName,
    senderUsername = senderUsername.ifBlank { senderId },
    recipientId = recipientId,
    recipeId = recipeId,
    recipeTitle = recipeTitle,
    text = text,
    isRead = isRead,
    createdAt = createdAt
)

fun UserDashboardStatsDto.toDomain(): UserDashboardStats {
    val parsedHistogram = (0..5).associateWith { star ->
        ratingsHistogram[star.toString()] ?: 0
    }
    return UserDashboardStats(
        totalViews = totalViews,
        totalLikes = totalLikes,
        totalComments = totalComments,
        averageRating = averageRating,
        ratingsHistogram = parsedHistogram,
        degraded = degraded
    )
}

fun CommentDto.toDomain(): Comment = Comment(
    id = id,
    recipeId = recipeId,
    authorId = authorId,
    authorName = authorName,
    authorUsername = authorUsername.ifBlank { authorId },
    authorAvatarUrl = NetworkConfig.resolveMediaUrl(authorAvatarUrl),
    text = text,
    rating = rating,
    createdAt = createdAt
)
