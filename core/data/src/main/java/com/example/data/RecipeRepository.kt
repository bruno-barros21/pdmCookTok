package com.example.data

import android.content.Context
import android.net.Uri
import com.example.database.RecipeDao
import com.example.database.RecipeEntity
import com.example.database.toDomain
import com.example.database.toEntity
import com.example.model.Recipe
import com.example.network.CookTokApi
import com.example.network.InventorySearchRequestDto
import com.example.network.LikeRequestDto
import com.example.network.MediaPartFactory
import com.example.network.NetworkConfig
import com.example.network.toDomain
import com.example.network.toDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

interface RecipeRepository {
    fun observeFeed(): Flow<List<Recipe>>
    fun observeFavorites(): Flow<List<Recipe>>
    fun searchLocalRecipes(query: String): Flow<List<Recipe>>
    suspend fun refreshFeed(filter: String = "recent", userId: String? = null): Result<Unit>
    suspend fun fetchNewRecipesSince(since: Long): Result<List<Recipe>>
    suspend fun searchByInventory(
        query: String = "",
        ingredients: List<String> = emptyList(),
        maxDurationMinutes: Int? = null,
        difficulties: List<String> = emptyList(),
        categories: List<String> = emptyList(),
        sortBy: String = "recent"
    ): Result<List<Recipe>>
    suspend fun uploadMedia(uriString: String, isVideo: Boolean, ownerId: String? = null): Result<String>
    suspend fun createRecipe(recipe: Recipe): Result<Recipe>
    suspend fun registerView(recipeId: String): Result<Int>
    suspend fun toggleFavorite(recipeId: String)
    suspend fun toggleLike(recipeId: String, userId: String? = null): Result<Unit>
}

@Singleton
class OfflineFirstRecipeRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recipeDao: RecipeDao,
    private val cookTokApi: CookTokApi,
    private val sessionManager: SessionManager
) : RecipeRepository {

    override fun observeFeed(): Flow<List<Recipe>> =
        recipeDao.observeAll().map { entities ->
            entities.map(RecipeEntity::toDomain)
        }

    override fun observeFavorites(): Flow<List<Recipe>> =
        recipeDao.observeFavorites().map { entities ->
            entities.map(RecipeEntity::toDomain)
        }

    override fun searchLocalRecipes(query: String): Flow<List<Recipe>> =
        (if (query.isBlank()) recipeDao.observeAll() else recipeDao.searchRecipes(query))
            .map { entities -> entities.map(RecipeEntity::toDomain) }

    override suspend fun refreshFeed(filter: String, userId: String?): Result<Unit> = runCatching {
        val remoteDtos = cookTokApi.fetchFeed(filter = filter)
        val effectiveUserId = userId ?: sessionManager.currentSession.userId

        // Graceful degradation: se o social-service estiver em baixo, continua com likes locais
        val likedIds = if (!effectiveUserId.isNullOrBlank()) {
            runCatching { cookTokApi.fetchUserLikes(effectiveUserId).toSet() }.getOrNull()
        } else {
            null
        }

        val entities = remoteDtos.map { dto ->
            val existing = recipeDao.getById(dto.id)
            val resolvedLiked = likedIds?.contains(dto.id) ?: existing?.isLiked ?: dto.isLiked
            dto.toDomain()
                .copy(
                    isFavorite = existing?.isFavorite ?: dto.isFavorite,
                    isLiked = resolvedLiked
                )
                .toEntity()
        }
        recipeDao.upsertAll(entities)
    }

    override suspend fun fetchNewRecipesSince(since: Long): Result<List<Recipe>> = runCatching {
        cookTokApi.fetchFeed(filter = "recent", since = since).map { it.toDomain() }
    }

    override suspend fun searchByInventory(
        query: String,
        ingredients: List<String>,
        maxDurationMinutes: Int?,
        difficulties: List<String>,
        categories: List<String>,
        sortBy: String
    ): Result<List<Recipe>> = runCatching {
        val remoteDtos = cookTokApi.searchByInventory(
            InventorySearchRequestDto(
                query = query.ifBlank { null },
                ingredients = ingredients,
                maxDurationMinutes = maxDurationMinutes,
                difficulties = difficulties,
                categories = categories,
                sortBy = sortBy
            )
        )
        val recipes = remoteDtos.map { it.toDomain() }
        recipeDao.upsertAll(recipes.map { it.toEntity() })
        recipes
    }.recoverCatching {
        // Fallback offline: filtra localmente no Room caso o recipe-service esteja inacessível
        val q = query.trim().lowercase()
        val terms = ingredients.map { it.trim().lowercase() }.filter { it.isNotBlank() }
        val localRecipes = recipeDao.getAllOnce().map(RecipeEntity::toDomain)
        localRecipes.filter { recipe ->
            val ingNames = recipe.ingredients.map { it.name.lowercase() }
            val matchesQuery = q.isBlank() ||
                recipe.title.lowercase().contains(q) ||
                recipe.category.lowercase().contains(q) ||
                ingNames.any { it.contains(q) }
            val matchesInventory = terms.isEmpty() || terms.all { term ->
                ingNames.any { it.contains(term) } || recipe.title.lowercase().contains(term)
            }
            val matchesDuration = maxDurationMinutes == null || recipe.durationMinutes <= maxDurationMinutes
            matchesQuery && matchesInventory && matchesDuration
        }
    }

    override suspend fun uploadMedia(
        uriString: String,
        isVideo: Boolean,
        ownerId: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            val mimeType = context.contentResolver.getType(uri)
                ?: if (isVideo) "video/mp4" else "image/jpeg"
            val ext = when {
                mimeType.contains("png") -> ".png"
                mimeType.contains("webp") -> ".webp"
                isVideo -> ".mp4"
                else -> ".jpg"
            }
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Não foi possível ler o ficheiro selecionado.")
            val fileName = "cooktok_${System.currentTimeMillis()}$ext"
            val uploaded = MediaPartFactory.uploadMediaBytes(
                api = cookTokApi,
                bytes = bytes,
                fileName = fileName,
                mimeType = mimeType,
                ownerId = ownerId
            )
            NetworkConfig.resolveMediaUrl(uploaded.url) ?: uploaded.url
        }
    }

    override suspend fun createRecipe(recipe: Recipe): Result<Recipe> = runCatching {
        // Guarda primeiro localmente para suporte offline imediato
        recipeDao.upsert(recipe.toEntity())
        val createdDto = cookTokApi.createRecipe(recipe.toDto())
        val syncedRecipe = createdDto.toDomain()
        recipeDao.upsert(syncedRecipe.toEntity())
        syncedRecipe
    }

    override suspend fun registerView(recipeId: String): Result<Int> = runCatching {
        val updated = cookTokApi.registerRecipeView(recipeId).toDomain()
        recipeDao.updateViews(recipeId, updated.viewsCount)
        updated.viewsCount
    }

    override suspend fun toggleFavorite(recipeId: String) {
        val current = recipeDao.getById(recipeId) ?: return
        recipeDao.setFavorite(recipeId, !current.isFavorite)
    }

    override suspend fun toggleLike(recipeId: String, userId: String?): Result<Unit> = runCatching {
        val effectiveUserId = userId ?: sessionManager.currentSession.userId ?: return@runCatching
        val current = recipeDao.getById(recipeId)
        if (current != null) {
            val newLiked = !current.isLiked
            val newCount = if (newLiked) current.likesCount + 1 else (current.likesCount - 1).coerceAtLeast(0)
            recipeDao.updateLike(recipeId, newLiked, newCount)
        }
        val response = cookTokApi.toggleLike(recipeId, LikeRequestDto(effectiveUserId))
        recipeDao.updateLike(recipeId, response.isLiked, response.likesCount)
    }
}
