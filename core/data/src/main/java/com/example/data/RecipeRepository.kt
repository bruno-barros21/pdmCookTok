package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import java.io.ByteArrayOutputStream
import com.example.database.RecipeDao
import com.example.database.RecipeEntity
import com.example.database.toDomain
import com.example.database.toEntity
import com.example.model.Difficulty
import com.example.model.Ingredient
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

    override suspend fun refreshFeed(filter: String, userId: String?): Result<Unit> {
        val networkResult = runCatching {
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

        // Se o backend estiver offline e a cache local Room ainda estiver vazia,
        // semeia receitas locais de demonstração para que o Feed nunca fique preso num ecrã vazio.
        if (networkResult.isFailure && recipeDao.getAllOnce().isEmpty()) {
            recipeDao.upsertAll(defaultOfflineSeedRecipes().map { it.toEntity() })
        }

        return networkResult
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
        // Preserva os estados locais de isFavorite e isLiked ao atualizar Room
        val mergedRecipes = remoteDtos.map { dto ->
            val existing = recipeDao.getById(dto.id)
            dto.toDomain().copy(
                isFavorite = existing?.isFavorite ?: dto.isFavorite,
                isLiked = existing?.isLiked ?: dto.isLiked
            )
        }
        recipeDao.upsertAll(mergedRecipes.map { it.toEntity() })
        mergedRecipes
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
            val rawMime = context.contentResolver.getType(uri)
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase()

            var mimeType = when {
                isVideo && rawMime in setOf("video/mp4", "video/3gpp", "video/3gp", "video/quicktime", "video/webm", "video/x-m4v") ->
                    rawMime!!
                isVideo -> "video/mp4"
                rawMime in setOf("image/jpeg", "image/jpg", "image/png", "image/webp") ->
                    rawMime!!
                else -> "image/jpeg"
            }

            var bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Não foi possível ler o ficheiro selecionado.")

            // Se a foto veio num formato não suportado diretamente (ex.: HEIC/HEIF), converte para JPEG
            if (!isVideo && rawMime != null && rawMime !in setOf("image/jpeg", "image/jpg", "image/png", "image/webp")) {
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (decoded != null) {
                    val out = ByteArrayOutputStream()
                    decoded.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    decoded.recycle()
                    bytes = out.toByteArray()
                    mimeType = "image/jpeg"
                }
            }

            val ext = when (mimeType) {
                "image/png" -> ".png"
                "image/webp" -> ".webp"
                "video/3gpp", "video/3gp" -> ".3gp"
                "video/quicktime" -> ".mov"
                "video/webm" -> ".webm"
                "video/mp4", "video/x-m4v" -> ".mp4"
                else -> if (isVideo) ".mp4" else ".jpg"
            }

            val fileName = "cooktok_${System.currentTimeMillis()}$ext"
            val uploaded = MediaPartFactory.uploadMediaBytes(
                api = cookTokApi,
                bytes = bytes,
                fileName = fileName,
                mimeType = mimeType,
                ownerId = ownerId
            )
            NetworkConfig.resolveMediaUrl(uploaded.url) ?: uploaded.url
        }.onFailure { err ->
            Log.e("CookTokUpload", "Falha no upload de media (isVideo=$isVideo, uri=$uriString): ${err.message}", err)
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
    }.recoverCatching {
        val existing = recipeDao.getById(recipeId)
        val incremented = (existing?.viewsCount ?: 0) + 1
        recipeDao.updateViews(recipeId, incremented)
        incremented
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

    private fun defaultOfflineSeedRecipes(): List<Recipe> = listOf(
        Recipe(
            id = "rec_tacos",
            title = "Tacos Mexicanos Crocantes",
            description = "Tortilhas estaladiças recheadas com carne temperada, lima fresca e coentros.",
            category = "Rápidas & Snacks",
            authorId = "user_1",
            authorName = "Chef Bruno",
            authorUsername = "chef_bruno",
            videoUrl = "https://assets.mixkit.co/videos/47555/47555-720.mp4",
            photoUrl = "https://images.unsplash.com/photo-1551504734-5ee1c4a1479b?w=900",
            ingredients = listOf(
                Ingredient("ing_t1", "Carne Picada", "350", "g"),
                Ingredient("ing_t2", "Tortilhas de Milho", "6", "un"),
                Ingredient("ing_t3", "Queijo", "100", "g"),
                Ingredient("ing_t4", "Cebola", "1", "un"),
                Ingredient("ing_t5", "Tomate", "2", "un")
            ),
            steps = listOf(
                "Saltear a carne picada com cebola, alho, cominhos e paprica fumada.",
                "Aquecer as tortilhas numa frigideira com um fio de azeite até ficarem ligeiramente crocantes.",
                "Rechear com carne, queijo derretido, tomate picado e finalizar com lima fresca."
            ),
            durationMinutes = 25,
            portions = 2,
            difficulty = Difficulty.MEDIUM,
            curiosities = "A palavra 'taco' deriva de um termo espanhol antigo que significava 'pedaço' — referindo-se à forma como o recheio é envolvido pela tortilha.",
            locationName = "Cidade do México",
            viewsCount = 640,
            likesCount = 48,
            commentsCount = 6,
            averageRating = 4.9f,
            ratingsCount = 12,
            createdAt = 1731554400000L
        ),
        Recipe(
            id = "rec_1",
            title = "Frango com Arroz Cremoso",
            description = "Perfeito para aproveitar sobras do frigorífico em 20 minutos.",
            category = "Tradicional",
            authorId = "user_1",
            authorName = "Chef Bruno",
            authorUsername = "chef_bruno",
            videoUrl = "https://assets.mixkit.co/videos/49231/49231-720.mp4",
            photoUrl = "https://images.unsplash.com/photo-1604908176997-125f25cc6f3d?w=900",
            ingredients = listOf(
                Ingredient("ing_1", "Frango", "300", "g"),
                Ingredient("ing_2", "Arroz", "200", "g"),
                Ingredient("ing_3", "Alho", "2", "dentes"),
                Ingredient("ing_4", "Natas", "100", "ml")
            ),
            steps = listOf(
                "Cortar o frango em cubos e dourar com alho e azeite.",
                "Juntar o arroz e envolver bem durante 2 minutos.",
                "Adicionar água a ferver, cozinhar 15 minutos e finalizar com natas."
            ),
            durationMinutes = 20,
            portions = 2,
            difficulty = Difficulty.EASY,
            curiosities = "Prato muito popular nas cozinhas universitárias portuguesas.",
            locationName = "Porto, Portugal",
            latitude = 41.1579,
            longitude = -8.6291,
            viewsCount = 340,
            likesCount = 18,
            commentsCount = 3,
            averageRating = 4.5f,
            ratingsCount = 8,
            createdAt = 1731540000000L
        ),
        Recipe(
            id = "rec_2",
            title = "Massa Carbonara Autêntica",
            description = "Sem natas! Apenas ovos, queijo pecorino e guanciale bem estaladiço.",
            category = "Massas",
            authorId = "user_2",
            authorName = "Maria Silva",
            authorUsername = "maria_cook",
            videoUrl = "https://assets.mixkit.co/videos/16589/16589-720.mp4",
            photoUrl = "https://images.unsplash.com/photo-1612874742237-6526221588e3?w=900",
            ingredients = listOf(
                Ingredient("ing_5", "Massa", "250", "g"),
                Ingredient("ing_6", "Ovo", "3", "un"),
                Ingredient("ing_7", "Queijo", "80", "g"),
                Ingredient("ing_8", "Bacon", "150", "g")
            ),
            steps = listOf(
                "Cozer a massa al dente em água com sal.",
                "Fritar o bacon/guanciale até ficar bem estaladiço.",
                "Misturar gemas com queijo pecorino e envolver na massa fora do lume."
            ),
            durationMinutes = 15,
            portions = 2,
            difficulty = Difficulty.MEDIUM,
            curiosities = "Originária da região do Lácio, em Itália.",
            locationName = "Roma, Itália",
            latitude = 41.9028,
            longitude = 12.4964,
            viewsCount = 512,
            likesCount = 34,
            commentsCount = 5,
            averageRating = 5.0f,
            ratingsCount = 14,
            createdAt = 1731543600000L
        ),
        Recipe(
            id = "rec_3",
            title = "Bacalhau à Brás Crocante",
            description = "O clássico português com batata palha estaladiça e ovos cremosos.",
            category = "Tradicional",
            authorId = "user_3",
            authorName = "Tiago Mendes",
            authorUsername = "chef_tiago",
            videoUrl = "https://assets.mixkit.co/videos/42909/42909-720.mp4",
            photoUrl = "https://images.unsplash.com/photo-1555939594-58d7cb561ad1?w=900",
            ingredients = listOf(
                Ingredient("ing_9", "Bacalhau", "400", "g"),
                Ingredient("ing_10", "Batata", "250", "g"),
                Ingredient("ing_11", "Cebola", "2", "un"),
                Ingredient("ing_12", "Ovo", "4", "un"),
                Ingredient("ing_13", "Azeite", "3", "c.s.")
            ),
            steps = listOf(
                "Refogar a cebola em azeite até ficar translúcida.",
                "Juntar o bacalhau desfiado e envolver com a batata palha.",
                "Adicionar os ovos batidos em lume brando até ficar cremoso e finalizar com salsa."
            ),
            durationMinutes = 30,
            portions = 4,
            difficulty = Difficulty.MEDIUM,
            curiosities = "Criado no Bairro Alto em Lisboa no século XIX.",
            locationName = "Lisboa, Portugal",
            latitude = 38.7223,
            longitude = -9.1393,
            viewsCount = 420,
            likesCount = 29,
            commentsCount = 4,
            averageRating = 4.6f,
            ratingsCount = 9,
            createdAt = 1731547200000L
        ),
        Recipe(
            id = "rec_4",
            title = "Mousse de Chocolate Caseira",
            description = "Apenas 3 ingredientes para uma mousse intensa e aveludada.",
            category = "Sobremesas",
            authorId = "user_4",
            authorName = "Inês Costa",
            authorUsername = "ines_pastelaria",
            videoUrl = "https://assets.mixkit.co/videos/46770/46770-720.mp4",
            photoUrl = "https://images.unsplash.com/photo-1541783245831-57d6fb0926d3?w=900",
            ingredients = listOf(
                Ingredient("ing_14", "Chocolate", "200", "g"),
                Ingredient("ing_15", "Ovo", "4", "un"),
                Ingredient("ing_16", "Açúcar", "60", "g")
            ),
            steps = listOf(
                "Derreter o chocolate em banho-maria e deixar arrefecer ligeiramente.",
                "Envolver as gemas no chocolate derretido.",
                "Bater as claras em castelo com açúcar e incorporar suavemente antes de levar ao frio."
            ),
            durationMinutes = 25,
            portions = 4,
            difficulty = Difficulty.EASY,
            curiosities = "Fica ainda melhor após 4 horas no frigorífico.",
            locationName = "Coimbra, Portugal",
            latitude = 40.2033,
            longitude = -8.4103,
            viewsCount = 290,
            likesCount = 21,
            commentsCount = 2,
            averageRating = 4.8f,
            ratingsCount = 7,
            createdAt = 1731550800000L
        )
    )
}
