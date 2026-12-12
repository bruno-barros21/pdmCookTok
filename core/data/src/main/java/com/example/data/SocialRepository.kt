package com.example.data

import com.example.database.FavoriteListDao
import com.example.database.FavoriteListEntity
import com.example.database.RecipeDao
import com.example.database.toDomain
import com.example.database.toEntity
import com.example.model.Comment
import com.example.model.DirectMessage
import com.example.model.FavoriteList
import com.example.model.UserDashboardStats
import com.example.network.AddRecipeToListRequestDto
import com.example.network.CommentDto
import com.example.network.CookTokApi
import com.example.network.CreateFavoriteListRequestDto
import com.example.network.DirectMessageDto
import com.example.network.LikeRequestDto
import com.example.network.RatingRequestDto
import com.example.network.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class RecipeRatingResult(
    val recipeId: String,
    val userRating: Int,
    val averageRating: Float,
    val ratingsCount: Int
)

interface SocialRepository {
    suspend fun toggleLike(recipeId: String, userId: String): Result<Pair<Boolean, Int>>
    suspend fun getUserLikedRecipeIds(userId: String): Result<Set<String>>
    suspend fun getComments(recipeId: String): Result<List<Comment>>
    suspend fun postComment(
        recipeId: String,
        authorId: String,
        authorName: String,
        authorUsername: String,
        text: String,
        rating: Int? = null
    ): Result<Comment>
    suspend fun rateRecipe(recipeId: String, userId: String, stars: Int): Result<RecipeRatingResult>
    suspend fun getUserRatings(userId: String): Result<Map<String, Int>>
    fun observeFavoriteLists(userId: String): Flow<List<FavoriteList>>
    suspend fun refreshFavoriteLists(userId: String): Result<List<FavoriteList>>
    suspend fun createFavoriteList(userId: String, name: String): Result<FavoriteList>
    suspend fun deleteFavoriteList(listId: String): Result<Unit>
    suspend fun addRecipeToList(userId: String, listId: String, recipeId: String): Result<Unit>
    suspend fun removeRecipeFromList(userId: String, listId: String, recipeId: String): Result<Unit>
    suspend fun sendMessage(
        senderId: String,
        senderName: String,
        senderUsername: String,
        recipientId: String,
        recipeId: String? = null,
        recipeTitle: String? = null,
        text: String = ""
    ): Result<DirectMessage>
    suspend fun getMessages(userId: String, since: Long? = null): Result<List<DirectMessage>>
    suspend fun getConversationMessages(peerId: String): Result<List<DirectMessage>> = Result.success(emptyList())
    suspend fun markConversationRead(peerId: String): Result<Unit> = Result.success(Unit)
    suspend fun getCreatorStats(userId: String, fallbackRecipeIds: List<String> = emptyList()): Result<UserDashboardStats>
}

@Singleton
class NetworkSocialRepository @Inject constructor(
    private val cookTokApi: CookTokApi,
    private val recipeDao: RecipeDao,
    private val favoriteListDao: FavoriteListDao
) : SocialRepository {

    override suspend fun toggleLike(recipeId: String, userId: String): Result<Pair<Boolean, Int>> = runCatching {
        val current = recipeDao.getById(recipeId)
        if (current != null) {
            val optimisticLiked = !current.isLiked
            val optimisticCount = if (optimisticLiked) current.likesCount + 1 else (current.likesCount - 1).coerceAtLeast(0)
            recipeDao.updateLike(recipeId, optimisticLiked, optimisticCount)
        }
        val response = cookTokApi.toggleLike(recipeId, LikeRequestDto(userId))
        recipeDao.updateLike(recipeId, response.isLiked, response.likesCount)
        response.isLiked to response.likesCount
    }

    override suspend fun getUserLikedRecipeIds(userId: String): Result<Set<String>> = runCatching {
        cookTokApi.fetchUserLikes(userId).toSet()
    }

    override suspend fun getComments(recipeId: String): Result<List<Comment>> = runCatching {
        cookTokApi.fetchComments(recipeId).map { it.toDomain() }
    }

    override suspend fun postComment(
        recipeId: String,
        authorId: String,
        authorName: String,
        authorUsername: String,
        text: String,
        rating: Int?
    ): Result<Comment> = runCatching {
        val saved = cookTokApi.postComment(
            recipeId = recipeId,
            comment = CommentDto(
                id = "com_${UUID.randomUUID().toString().take(8)}",
                recipeId = recipeId,
                authorId = authorId,
                authorName = authorName,
                authorUsername = authorUsername,
                text = text,
                rating = rating
            )
        ).toDomain()
        recipeDao.incrementCommentsCount(recipeId)
        saved
    }

    override suspend fun rateRecipe(recipeId: String, userId: String, stars: Int): Result<RecipeRatingResult> = runCatching {
        val clamped = stars.coerceIn(0, 5)
        val res = cookTokApi.rateRecipe(recipeId, RatingRequestDto(userId = userId, stars = clamped))
        recipeDao.updateRating(recipeId, res.averageRating, res.ratingsCount)
        RecipeRatingResult(
            recipeId = res.recipeId,
            userRating = res.userRating,
            averageRating = res.averageRating,
            ratingsCount = res.ratingsCount
        )
    }

    override suspend fun getUserRatings(userId: String): Result<Map<String, Int>> = runCatching {
        cookTokApi.fetchUserRatings(userId)
    }

    override fun observeFavoriteLists(userId: String): Flow<List<FavoriteList>> =
        favoriteListDao.observeByUser(userId).map { entities ->
            entities.map(FavoriteListEntity::toDomain)
        }

    override suspend fun refreshFavoriteLists(userId: String): Result<List<FavoriteList>> = runCatching {
        val lists = cookTokApi.fetchFavoriteLists(userId).map { it.toDomain() }
        favoriteListDao.deleteByUser(userId)
        favoriteListDao.upsertAll(lists.map { it.toEntity(userId) })
        lists
    }

    override suspend fun createFavoriteList(userId: String, name: String): Result<FavoriteList> = runCatching {
        val created = cookTokApi.createFavoriteList(userId, CreateFavoriteListRequestDto(name)).toDomain()
        favoriteListDao.upsert(created.toEntity(userId))
        created
    }.recoverCatching {
        val local = FavoriteList(id = "local_list_${System.currentTimeMillis()}", name = name)
        favoriteListDao.upsert(local.toEntity(userId))
        local
    }

    override suspend fun deleteFavoriteList(listId: String): Result<Unit> = runCatching {
        favoriteListDao.deleteById(listId)
        cookTokApi.deleteFavoriteList(listId)
    }

    override suspend fun addRecipeToList(userId: String, listId: String, recipeId: String): Result<Unit> = runCatching {
        val existing = favoriteListDao.getByUserOnce(userId).firstOrNull { it.id == listId }
        if (existing != null) {
            val domain = existing.toDomain()
            val updated = domain.copy(recipeIds = (domain.recipeIds + recipeId).distinct())
            favoriteListDao.upsert(updated.toEntity(userId))
        }
        recipeDao.setFavorite(recipeId, true)
        cookTokApi.addRecipeToList(listId, AddRecipeToListRequestDto(recipeId))
    }

    override suspend fun removeRecipeFromList(userId: String, listId: String, recipeId: String): Result<Unit> = runCatching {
        val existing = favoriteListDao.getByUserOnce(userId).firstOrNull { it.id == listId }
        if (existing != null) {
            val domain = existing.toDomain()
            val updated = domain.copy(recipeIds = domain.recipeIds - recipeId)
            favoriteListDao.upsert(updated.toEntity(userId))
        }
        cookTokApi.removeRecipeFromList(listId, recipeId)
    }

    override suspend fun sendMessage(
        senderId: String,
        senderName: String,
        senderUsername: String,
        recipientId: String,
        recipeId: String?,
        recipeTitle: String?,
        text: String
    ): Result<DirectMessage> = runCatching {
        cookTokApi.sendDirectMessage(
            DirectMessageDto(
                senderId = senderId,
                senderName = senderName,
                senderUsername = senderUsername,
                recipientId = recipientId,
                recipeId = recipeId,
                recipeTitle = recipeTitle,
                text = text
            )
        ).toDomain()
    }

    override suspend fun getMessages(userId: String, since: Long?): Result<List<DirectMessage>> = runCatching {
        cookTokApi.fetchDirectMessages(userId = userId, since = since).map { it.toDomain() }
    }

    override suspend fun getConversationMessages(peerId: String): Result<List<DirectMessage>> = runCatching {
        cookTokApi.fetchConversationMessages(peerId = peerId).map { it.toDomain() }
    }

    override suspend fun markConversationRead(peerId: String): Result<Unit> = runCatching {
        cookTokApi.markConversationRead(peerId = peerId)
    }

    override suspend fun getCreatorStats(
        userId: String,
        fallbackRecipeIds: List<String>
    ): Result<UserDashboardStats> = runCatching {
        val idsParam = fallbackRecipeIds.takeIf { it.isNotEmpty() }?.joinToString(",")
        cookTokApi.fetchUserStats(userId = userId, recipeIds = idsParam).toDomain()
    }
}
