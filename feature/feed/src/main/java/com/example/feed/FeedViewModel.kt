package com.example.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RecipeRepository
import com.example.data.SessionManager
import com.example.data.SocialRepository
import com.example.data.UserRepository
import com.example.model.Comment
import com.example.model.Recipe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val recipeRepository: RecipeRepository,
    private val userRepository: UserRepository,
    private val socialRepository: SocialRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedUiState())
    val uiState: StateFlow<FeedUiState> = _uiState.asStateFlow()

    private var allRecipesCache: List<Recipe> = emptyList()
    private var allFeedItems: List<FeedRecipeItem> = emptyList()
    private var myRatingsByRecipe: Map<String, Int> = emptyMap()
    private val commentsCache = mutableMapOf<String, List<FeedComment>>()
    private val viewedInSession = mutableSetOf<String>()

    init {
        observeSession()
        observeRecipesOfflineFirst()
        refreshFeedFromBackend()
    }

    private fun observeSession() {
        viewModelScope.launch {
            sessionManager.session.collect { session ->
                _uiState.update {
                    it.copy(
                        isGuest = session.isGuest,
                        currentUsername = session.username,
                        userPreferredCategories = session.preferredCategories.toSet()
                    )
                }
                if (!session.isGuest && !session.userId.isNullOrBlank()) {
                    loadUserSocialContext(session.userId!!)
                    refreshFeedFromBackend(userId = session.userId)
                } else {
                    myRatingsByRecipe = emptyMap()
                    _uiState.update { it.copy(followedAuthorIds = emptySet()) }
                    rebuildFeedItemsFromCache()
                }
            }
        }
    }

    private fun loadUserSocialContext(userId: String) {
        viewModelScope.launch {
            userRepository.getFriends(userId).onSuccess { friends ->
                val followedIds = friends.map { it.id }.toSet()
                val feedFriends = friends.map { u ->
                    FeedFriend(
                        id = u.id,
                        displayName = u.displayName,
                        username = u.username,
                        bio = u.bio,
                        followersCount = u.followersCount,
                        followingCount = u.followingCount,
                        publishedRecipes = allRecipesCache.filter { it.authorId == u.id }
                    )
                }
                _uiState.update {
                    it.copy(
                        followedAuthorIds = followedIds,
                        friends = feedFriends
                    )
                }
                recomputeFeedOrderAndFilters()
            }
        }
        viewModelScope.launch {
            socialRepository.getUserRatings(userId).onSuccess { ratings ->
                myRatingsByRecipe = ratings
                rebuildFeedItemsFromCache()
            }
        }
    }

    fun refreshFeedFromBackend(
        filter: String = "recent",
        userId: String? = sessionManager.currentSession.userId
    ) {
        viewModelScope.launch {
            val result = recipeRepository.refreshFeed(filter = filter, userId = userId)
            if (result.isFailure) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isOfflineFallback = true
                    )
                }
            } else {
                _uiState.update { it.copy(isOfflineFallback = false) }
            }
        }
    }

    private fun observeRecipesOfflineFirst() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            recipeRepository.observeFeed()
                .catch {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isOfflineFallback = true,
                            userMessage = "Modo offline ativo: a mostrar dados locais disponíveis."
                        )
                    }
                }
                .collect { recipes ->
                    allRecipesCache = recipes
                    _uiState.update { it.copy(isLoading = false) }
                    rebuildFeedItemsFromCache()
                }
        }
    }

    private fun rebuildFeedItemsFromCache() {
        allFeedItems = allRecipesCache.map { recipe ->
            val ingredients = recipe.ingredients.map { ing ->
                val qty = listOf(ing.quantity, ing.unit).filter { it.isNotBlank() }.joinToString(" ")
                if (qty.isNotBlank()) "${ing.name} ($qty)" else ing.name
            }.filter { it.isNotBlank() }

            FeedRecipeItem(
                recipe = recipe,
                authorDisplayName = recipe.authorName.ifBlank { "Chef CookTok" },
                authorUsername = recipe.authorUsername.ifBlank { recipe.authorId },
                category = recipe.category.ifBlank { "Prato Principal" },
                description = recipe.description.ifBlank {
                    "Receita de ${recipe.title} pronta em ${recipe.durationMinutes} minutos."
                },
                servings = recipe.portions.coerceAtLeast(1),
                ingredientNames = ingredients,
                preparationSteps = recipe.steps,
                viewsCount = recipe.viewsCount,
                likesCount = recipe.likesCount,
                commentsCount = maxOf(recipe.commentsCount, commentsCache[recipe.id]?.size ?: 0),
                isLikedByMe = recipe.isLiked,
                isFavoriteByMe = recipe.isFavorite,
                averageRating = recipe.averageRating,
                ratingsCount = recipe.ratingsCount,
                myStarRating = myRatingsByRecipe[recipe.id],
                comments = commentsCache[recipe.id] ?: emptyList()
            )
        }
        recomputeFeedOrderAndFilters()
    }

    fun onRecipeViewed(recipeId: String) {
        if (recipeId in viewedInSession) return
        viewedInSession.add(recipeId)
        viewModelScope.launch {
            recipeRepository.registerView(recipeId)
        }
    }

    // --- Algoritmo do CookTok + Filtros por Rating e Categoria ---
    private fun recomputeFeedOrderAndFilters() {
        val state = _uiState.value
        val filters = state.filterState

        val filtered = allFeedItems.filter { item ->
            val matchesRating = filters.minRating == null || item.averageRating >= filters.minRating
            val matchesCategory = filters.selectedCategory == null ||
                item.category.equals(filters.selectedCategory, ignoreCase = true)
            matchesRating && matchesCategory
        }

        val sorted = when (filters.sortMode) {
            FeedSortMode.COOKTOK_ALGORITHM -> {
                if (state.isGuest) {
                    // Visitantes: ordenação por ratings, visualizações e interações
                    filtered.sortedByDescending {
                        (it.averageRating * 100f) + (it.viewsCount * 0.15f) + (it.likesCount * 5f)
                    }
                } else {
                    // Utilizadores registados: interesses/categorias + autores seguidos + rating
                    filtered.sortedByDescending { item ->
                        val interestBonus = if (item.category in state.userPreferredCategories) 150f else 0f
                        val followingBonus = if (item.recipe.authorId in state.followedAuthorIds) 100f else 0f
                        interestBonus + followingBonus + (item.averageRating * 40f) + (item.likesCount * 3f)
                    }
                }
            }
            FeedSortMode.HIGHEST_RATING -> filtered.sortedByDescending { it.averageRating }
            FeedSortMode.MOST_LIKED -> filtered.sortedByDescending { it.likesCount }
            FeedSortMode.MOST_VIEWED -> filtered.sortedByDescending { it.viewsCount }
            FeedSortMode.NEWEST -> filtered.sortedByDescending { it.recipe.createdAt }
        }

        val refreshedDetail = state.selectedRecipeForDetails?.let { open ->
            sorted.firstOrNull { it.recipe.id == open.recipe.id } ?: open
        }
        val refreshedComments = state.selectedRecipeForComments?.let { open ->
            sorted.firstOrNull { it.recipe.id == open.recipe.id } ?: open
        }
        val refreshedRating = state.selectedRecipeForRating?.let { open ->
            sorted.firstOrNull { it.recipe.id == open.recipe.id } ?: open
        }

        _uiState.update {
            it.copy(
                feedItems = sorted,
                selectedRecipeForDetails = refreshedDetail,
                selectedRecipeForComments = refreshedComments,
                selectedRecipeForRating = refreshedRating
            )
        }
    }

    // --- Botão Seguir Dinâmico ---
    fun toggleFollowAuthor(authorId: String, authorUsername: String) {
        val userId = sessionManager.currentSession.userId
        if (_uiState.value.isGuest || userId.isNullOrBlank()) {
            notifyGuestRestriction("seguir @$authorUsername")
            return
        }
        if (authorId == userId) {
            _uiState.update { it.copy(userMessage = "Esta receita é tua!") }
            return
        }

        val alreadyFollowing = authorId in _uiState.value.followedAuthorIds
        viewModelScope.launch {
            val result = if (alreadyFollowing) {
                userRepository.unfollowUser(userId, authorId)
            } else {
                userRepository.followUser(userId, authorId)
            }

            result.onSuccess {
                _uiState.update { state ->
                    val updated = if (alreadyFollowing) {
                        state.followedAuthorIds - authorId
                    } else {
                        state.followedAuthorIds + authorId
                    }
                    state.copy(
                        followedAuthorIds = updated,
                        userMessage = if (alreadyFollowing) {
                            "Deixaste de seguir @$authorUsername."
                        } else {
                            "Agora segues @$authorUsername!"
                        }
                    )
                }
                loadUserSocialContext(userId)
            }.onFailure {
                _uiState.update {
                    it.copy(userMessage = "Serviço de utilizadores indisponível de momento.")
                }
            }
        }
    }

    // --- Like (Bloqueado para Visitantes) ---
    fun toggleLike(recipeId: String) {
        val userId = sessionManager.currentSession.userId
        if (_uiState.value.isGuest || userId.isNullOrBlank()) {
            notifyGuestRestriction("dar gosto nas receitas")
            return
        }

        viewModelScope.launch {
            val result = socialRepository.toggleLike(recipeId, userId)
            if (result.isFailure) {
                _uiState.update {
                    it.copy(userMessage = "Gosto guardado localmente (social-service offline).")
                }
            }
        }
    }

    // --- Favorito (Bloqueado para Visitantes) ---
    fun toggleFavorite(recipeId: String) {
        if (_uiState.value.isGuest) {
            notifyGuestRestriction("guardar receitas nos favoritos")
            return
        }

        val item = allFeedItems.firstOrNull { it.recipe.id == recipeId }
        val nowFav = !(item?.isFavoriteByMe ?: false)
        _uiState.update {
            it.copy(
                userMessage = if (nowFav) {
                    "\"${item?.recipe?.title.orEmpty()}\" guardada nos Favoritos!"
                } else {
                    "\"${item?.recipe?.title.orEmpty()}\" removida dos Favoritos."
                }
            )
        }
        viewModelScope.launch {
            recipeRepository.toggleFavorite(recipeId)
        }
    }

    // --- Avaliação 0 a 5 Estrelas ---
    fun openRatingDialog(item: FeedRecipeItem) {
        if (_uiState.value.isGuest) {
            notifyGuestRestriction("avaliar receitas com estrelas")
            return
        }
        _uiState.update { it.copy(selectedRecipeForRating = item) }
    }

    fun closeRatingDialog() {
        _uiState.update { it.copy(selectedRecipeForRating = null) }
    }

    fun submitStarRating(recipeId: String, stars: Int) {
        val userId = sessionManager.currentSession.userId
        if (_uiState.value.isGuest || userId.isNullOrBlank()) {
            notifyGuestRestriction("avaliar receitas")
            return
        }
        val clamped = stars.coerceIn(0, 5)
        viewModelScope.launch {
            socialRepository.rateRecipe(recipeId, userId, clamped)
                .onSuccess { res ->
                    myRatingsByRecipe = myRatingsByRecipe + (recipeId to res.userRating)
                    _uiState.update {
                        it.copy(
                            selectedRecipeForRating = null,
                            userMessage = "Avaliação de ${res.userRating} ★ registada!"
                        )
                    }
                    rebuildFeedItemsFromCache()
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            selectedRecipeForRating = null,
                            userMessage = "Não foi possível enviar a avaliação (social-service offline)."
                        )
                    }
                }
        }
    }

    // --- Comentários (Todos veem; apenas registados podem publicar) ---
    fun openCommentsSheet(item: FeedRecipeItem) {
        _uiState.update {
            it.copy(
                selectedRecipeForComments = item,
                isLoadingComments = true
            )
        }
        viewModelScope.launch {
            socialRepository.getComments(item.recipe.id)
                .onSuccess { comments ->
                    commentsCache[item.recipe.id] = comments.map { it.toFeedComment() }
                    _uiState.update { it.copy(isLoadingComments = false) }
                    rebuildFeedItemsFromCache()
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            isLoadingComments = false,
                            userMessage = "Comentários temporariamente indisponíveis (social-service offline)."
                        )
                    }
                }
        }
    }

    fun closeCommentsSheet() {
        _uiState.update { it.copy(selectedRecipeForComments = null) }
    }

    fun addComment(recipeId: String, commentText: String) {
        val session = sessionManager.currentSession
        val userId = session.userId
        if (session.isGuest || userId.isNullOrBlank()) {
            notifyGuestRestriction("escrever comentários")
            return
        }
        val clean = commentText.trim()
        if (clean.isBlank()) return

        viewModelScope.launch {
            socialRepository.postComment(
                recipeId = recipeId,
                authorId = userId,
                authorName = session.displayName ?: "Chef CookTok",
                authorUsername = session.username ?: userId,
                text = clean
            ).onSuccess { saved ->
                val current = commentsCache[recipeId].orEmpty()
                commentsCache[recipeId] = listOf(saved.toFeedComment()) + current
                rebuildFeedItemsFromCache()
            }.onFailure {
                _uiState.update {
                    it.copy(userMessage = "Não foi possível publicar o comentário (social-service offline).")
                }
            }
        }
    }

    private fun Comment.toFeedComment(): FeedComment {
        val minutesAgo = ((System.currentTimeMillis() - createdAt) / 60_000L).coerceAtLeast(0L)
        val label = when {
            minutesAgo < 1 -> "agora"
            minutesAgo < 60 -> "há ${minutesAgo}m"
            minutesAgo < 1440 -> "há ${minutesAgo / 60}h"
            else -> "há ${minutesAgo / 1440}d"
        }
        return FeedComment(
            id = id,
            authorUsername = authorUsername.ifBlank { authorName },
            text = text,
            timestampLabel = label
        )
    }

    // --- Detalhes da Receita ---
    fun openRecipeDetails(item: FeedRecipeItem) {
        _uiState.update { it.copy(selectedRecipeForDetails = item) }
    }

    fun closeRecipeDetails() {
        _uiState.update { it.copy(selectedRecipeForDetails = null) }
    }

    // --- Filtros ---
    fun setFilterSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isFilterSheetOpen = open) }
    }

    fun applyFilters(newFilterState: FeedFilterState) {
        _uiState.update {
            it.copy(
                filterState = newFilterState,
                isFilterSheetOpen = false
            )
        }
        recomputeFeedOrderAndFilters()
    }

    fun resetFilters() {
        _uiState.update {
            it.copy(
                filterState = FeedFilterState(),
                isFilterSheetOpen = false
            )
        }
        recomputeFeedOrderAndFilters()
    }

    // --- Amigos ---
    fun setFriendsSheetOpen(open: Boolean) {
        if (open) {
            val userId = sessionManager.currentSession.userId
            if (!userId.isNullOrBlank()) {
                loadUserSocialContext(userId)
            } else {
                // Visitantes podem consultar utilizadores registados disponíveis
                viewModelScope.launch {
                    userRepository.searchUsers("").onSuccess { users ->
                        val mapped = users.map { u ->
                            FeedFriend(
                                id = u.id,
                                displayName = u.displayName,
                                username = u.username,
                                bio = u.bio,
                                followersCount = u.followersCount,
                                followingCount = u.followingCount,
                                publishedRecipes = allRecipesCache.filter { it.authorId == u.id }
                            )
                        }
                        _uiState.update { it.copy(friends = mapped) }
                    }
                }
            }
        }
        _uiState.update { it.copy(isFriendsSheetOpen = open) }
    }

    fun inspectFriendProfile(friend: FeedFriend) {
        _uiState.update {
            it.copy(
                isFriendsSheetOpen = false,
                inspectedFriend = friend
            )
        }
    }

    fun closeInspectedFriendProfile() {
        _uiState.update { it.copy(inspectedFriend = null) }
    }

    // --- Partilha Direta de Receita com Outro Utilizador Registado ---
    fun openShareDialog(item: FeedRecipeItem) {
        val userId = sessionManager.currentSession.userId
        if (_uiState.value.isGuest || userId.isNullOrBlank()) {
            notifyGuestRestriction("partilhar receitas com outros utilizadores")
            return
        }
        viewModelScope.launch {
            userRepository.searchUsers("", requesterId = userId).onSuccess { users ->
                val recipients = users.filter { it.id != userId }.map { u ->
                    FeedFriend(
                        id = u.id,
                        displayName = u.displayName,
                        username = u.username,
                        bio = u.bio,
                        followersCount = u.followersCount,
                        followingCount = u.followingCount,
                        publishedRecipes = allRecipesCache.filter { it.authorId == u.id }
                    )
                }
                _uiState.update {
                    it.copy(
                        friends = recipients,
                        selectedRecipeForShare = item
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(selectedRecipeForShare = item) }
            }
        }
    }

    fun closeShareDialog() {
        _uiState.update { it.copy(selectedRecipeForShare = null) }
    }

    fun confirmShareWithFriend(item: FeedRecipeItem, friend: FeedFriend) {
        val session = sessionManager.currentSession
        val userId = session.userId ?: return
        viewModelScope.launch {
            socialRepository.sendMessage(
                senderId = userId,
                senderName = session.displayName ?: "Chef CookTok",
                senderUsername = session.username ?: userId,
                recipientId = friend.id,
                recipeId = item.recipe.id,
                recipeTitle = item.recipe.title,
                text = "Partilhei esta receita contigo!"
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        selectedRecipeForShare = null,
                        userMessage = "Receita \"${item.recipe.title}\" partilhada com @${friend.username}!"
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        selectedRecipeForShare = null,
                        userMessage = "Falha ao partilhar receita (social-service offline)."
                    )
                }
            }
        }
    }

    private fun notifyGuestRestriction(actionLabel: String) {
        _uiState.update {
            it.copy(userMessage = "Cria conta ou inicia sessão para $actionLabel.")
        }
    }

    fun clearUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }
}
