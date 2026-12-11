package com.example.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RecipeRepository
import com.example.data.SessionManager
import com.example.data.SocialRepository
import com.example.data.UserRepository
import com.example.model.Comment
import com.example.model.FavoriteList
import com.example.model.Recipe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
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
    private var customListsCache: List<FavoriteList> = emptyList()
    private var favoriteListsJob: Job? = null
    private val commentsCache = mutableMapOf<String, List<FeedComment>>()
    private val viewedInSession = mutableSetOf<String>()

    /**
     * Mantém a ordem estável dos itens já apresentados no VerticalPager para evitar que o
     * Feed salte ou volte para cima quando views/likes/favoritos atualizam em Room.
     * Só é recalculada quando o utilizador muda filtros/ordenação, faz refresh explícito
     * ou inicia/termina sessão.
     */
    private var lockedOrderIds: List<String> = emptyList()
    private var needsReshuffle: Boolean = true
    private var lastSessionUserId: String? = null

    init {
        observeRecipesOfflineFirst()
        observeSession()
    }

    private fun observeSession() {
        viewModelScope.launch {
            sessionManager.session.collect { session ->
                val sessionChanged = lastSessionUserId != session.userId ||
                    _uiState.value.isGuest != session.isGuest
                lastSessionUserId = session.userId

                _uiState.update {
                    it.copy(
                        isGuest = session.isGuest,
                        currentUserId = session.userId,
                        currentUsername = session.username,
                        userPreferredCategories = session.preferredCategories.toSet()
                    )
                }

                if (sessionChanged) {
                    viewedInSession.clear()
                    needsReshuffle = true
                }

                if (!session.isGuest && !session.userId.isNullOrBlank()) {
                    observeFavoriteLists(session.userId!!)
                    loadUserSocialContext(session.userId!!)
                    refreshFeedFromBackend(userId = session.userId, reshuffle = sessionChanged)
                } else {
                    favoriteListsJob?.cancel()
                    customListsCache = emptyList()
                    myRatingsByRecipe = emptyMap()
                    _uiState.update {
                        it.copy(
                            followedAuthorIds = emptySet(),
                            friends = emptyList(),
                            customFavoriteLists = emptyList(),
                            selectedRecipeForSave = null
                        )
                    }
                    refreshFeedFromBackend(userId = null, reshuffle = sessionChanged)
                }
            }
        }
    }

    private fun observeFavoriteLists(userId: String) {
        favoriteListsJob?.cancel()
        favoriteListsJob = viewModelScope.launch {
            socialRepository.observeFavoriteLists(userId).collect { lists ->
                customListsCache = lists
                _uiState.update { it.copy(customFavoriteLists = lists) }
                rebuildFeedItemsFromCache(reshuffle = false)
            }
        }
        viewModelScope.launch {
            socialRepository.refreshFavoriteLists(userId)
        }
    }

    private fun loadUserSocialContext(userId: String) {
        // 1. Utilizadores que o utilizador segue (mesmo unilateralmente) -> botão "Seguir" e algoritmo "Para Ti"
        viewModelScope.launch {
            userRepository.getFollowing(userId).onSuccess { following ->
                val followedIds = following.map { it.id }.toSet()
                _uiState.update { it.copy(followedAuthorIds = followedIds) }
                recomputeFeedOrderAndFilters(reshuffle = false)
            }
        }
        // 2. Amigos = APENAS seguimento mútuo (A segue B E B segue A)
        viewModelScope.launch {
            userRepository.getFriends(userId).onSuccess { friends ->
                val feedFriends = friends.map { u ->
                    FeedFriend(
                        id = u.id,
                        displayName = u.displayName,
                        username = u.username,
                        bio = u.bio,
                        avatarUrl = u.avatarUrl,
                        followersCount = u.followersCount,
                        followingCount = u.followingCount,
                        publishedRecipes = allRecipesCache.filter { it.authorId == u.id }
                    )
                }
                _uiState.update { it.copy(friends = feedFriends) }
            }
        }
        viewModelScope.launch {
            socialRepository.getUserRatings(userId).onSuccess { ratings ->
                myRatingsByRecipe = ratings
                rebuildFeedItemsFromCache(reshuffle = false)
            }
        }
    }

    fun refreshFeedFromBackend(
        filter: String = "recent",
        userId: String? = sessionManager.currentSession.userId,
        reshuffle: Boolean = true
    ) {
        viewModelScope.launch {
            if (reshuffle) {
                needsReshuffle = true
            }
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
                            userMessage = "Modo offline ativo: a mostrar receitas guardadas."
                        )
                    }
                }
                .collect { recipes ->
                    allRecipesCache = recipes
                    _uiState.update { it.copy(isLoading = false) }
                    rebuildFeedItemsFromCache(reshuffle = false)
                }
        }
    }

    private fun rebuildFeedItemsFromCache(reshuffle: Boolean = false) {
        val recipeIdsInLists = customListsCache.flatMap { it.recipeIds }.toSet()
        allFeedItems = allRecipesCache.map { recipe ->
            val ingredients = recipe.ingredients.map { ing ->
                val qty = listOf(ing.quantity, ing.unit).filter { it.isNotBlank() }.joinToString(" ")
                if (qty.isNotBlank()) "${ing.name} — $qty" else ing.name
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
                isFavoriteByMe = recipe.isFavorite || recipe.id in recipeIdsInLists,
                averageRating = recipe.averageRating,
                ratingsCount = recipe.ratingsCount,
                myStarRating = myRatingsByRecipe[recipe.id],
                comments = commentsCache[recipe.id] ?: emptyList()
            )
        }
        recomputeFeedOrderAndFilters(reshuffle = reshuffle)
    }

    fun onRecipeViewed(recipeId: String) {
        val currentUserId = sessionManager.currentSession.userId
        val recipe = allRecipesCache.firstOrNull { it.id == recipeId }
        // Não contabiliza auto-visualizações do próprio autor na sua receita
        if (!currentUserId.isNullOrBlank() && recipe != null && recipe.authorId == currentUserId) {
            return
        }
        val sessionViewKey = "${currentUserId ?: "guest"}:$recipeId"
        if (sessionViewKey in viewedInSession) return
        viewedInSession.add(sessionViewKey)
        viewModelScope.launch {
            recipeRepository.registerView(recipeId)
        }
    }

    // --- Algoritmo do CookTok + Filtros por Rating, Categoria, Duração e Dificuldade ---
    private fun recomputeFeedOrderAndFilters(reshuffle: Boolean) {
        val state = _uiState.value
        val filters = state.filterState

        val filtered = allFeedItems.filter { item ->
            val matchesRating = filters.minRating == null || item.averageRating >= filters.minRating
            val matchesCategory = filters.selectedCategory == null ||
                item.category.equals(filters.selectedCategory, ignoreCase = true)
            val matchesDuration = filters.maxDurationMinutes == null ||
                item.recipe.durationMinutes <= filters.maxDurationMinutes

            val diffLabel = when (item.recipe.difficulty.name) {
                "EASY" -> "Fácil"
                "MEDIUM" -> "Média"
                "HARD" -> "Difícil"
                else -> item.recipe.difficulty.name
            }
            val matchesDifficulty = filters.selectedDifficulty == null ||
                item.recipe.difficulty.name.equals(filters.selectedDifficulty, ignoreCase = true) ||
                diffLabel.equals(filters.selectedDifficulty, ignoreCase = true)

            matchesRating && matchesCategory && matchesDuration && matchesDifficulty
        }

        val shouldResort = reshuffle || needsReshuffle || lockedOrderIds.isEmpty()
        val ordered: List<FeedRecipeItem> = if (shouldResort) {
            val sorted = sortItems(filtered, state)
            if (sorted.isNotEmpty()) {
                lockedOrderIds = sorted.map { it.recipe.id }
                needsReshuffle = false
            }
            sorted
        } else {
            val byId = filtered.associateBy { it.recipe.id }
            val existingInOrder = lockedOrderIds.mapNotNull { byId[it] }
            val existingIdSet = existingInOrder.map { it.recipe.id }.toSet()
            val newlyAdded = filtered.filter { it.recipe.id !in existingIdSet }
                .sortedByDescending { it.recipe.createdAt }
            // Novas receitas aparecem no fim para não deslocar o índice da página atual,
            // a menos que o utilizador abra diretamente via targetRecipeId.
            val combined = existingInOrder + newlyAdded
            if (newlyAdded.isNotEmpty()) {
                lockedOrderIds = combined.map { it.recipe.id }
            }
            combined
        }

        val refreshedDetail = state.selectedRecipeForDetails?.let { open ->
            ordered.firstOrNull { it.recipe.id == open.recipe.id } ?: open
        }
        val refreshedComments = state.selectedRecipeForComments?.let { open ->
            ordered.firstOrNull { it.recipe.id == open.recipe.id } ?: open
        }
        val refreshedRating = state.selectedRecipeForRating?.let { open ->
            ordered.firstOrNull { it.recipe.id == open.recipe.id } ?: open
        }
        val refreshedSave = state.selectedRecipeForSave?.let { open ->
            ordered.firstOrNull { it.recipe.id == open.recipe.id } ?: open
        }

        _uiState.update {
            it.copy(
                feedItems = ordered,
                selectedRecipeForDetails = refreshedDetail,
                selectedRecipeForComments = refreshedComments,
                selectedRecipeForRating = refreshedRating,
                selectedRecipeForSave = refreshedSave
            )
        }
    }

    private fun sortItems(
        filtered: List<FeedRecipeItem>,
        state: FeedUiState
    ): List<FeedRecipeItem> = when (state.filterState.sortMode) {
        FeedSortMode.COOKTOK_ALGORITHM -> {
            if (state.isGuest) {
                filtered.sortedByDescending {
                    (it.averageRating * 100f) + (it.viewsCount * 0.15f) + (it.likesCount * 5f)
                }
            } else {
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

    // --- Guardar Receita: Janela de Favoritos Gerais + Listas Personalizadas ---
    fun openSaveSheet(item: FeedRecipeItem) {
        val userId = sessionManager.currentSession.userId
        if (_uiState.value.isGuest || userId.isNullOrBlank()) {
            notifyGuestRestriction("guardar receitas nos favoritos ou listas")
            return
        }
        viewModelScope.launch {
            socialRepository.refreshFavoriteLists(userId)
        }
        _uiState.update { it.copy(selectedRecipeForSave = item) }
    }

    fun closeSaveSheet() {
        _uiState.update { it.copy(selectedRecipeForSave = null) }
    }

    fun toggleGeneralFavorite(recipeId: String) {
        if (_uiState.value.isGuest) {
            notifyGuestRestriction("guardar receitas nos favoritos")
            return
        }

        val item = allFeedItems.firstOrNull { it.recipe.id == recipeId }
        val nowFav = !(item?.recipe?.isFavorite ?: false)
        _uiState.update {
            it.copy(
                userMessage = if (nowFav) {
                    "\"${item?.recipe?.title.orEmpty()}\" guardada nos Favoritos gerais!"
                } else {
                    "\"${item?.recipe?.title.orEmpty()}\" removida dos Favoritos gerais."
                }
            )
        }
        viewModelScope.launch {
            recipeRepository.toggleFavorite(recipeId)
        }
    }

    fun toggleRecipeInCustomList(recipeId: String, listId: String) {
        val userId = sessionManager.currentSession.userId ?: return
        val targetList = customListsCache.firstOrNull { it.id == listId } ?: return
        val alreadyIn = recipeId in targetList.recipeIds
        viewModelScope.launch {
            if (alreadyIn) {
                socialRepository.removeRecipeFromList(userId, listId, recipeId)
                _uiState.update { it.copy(userMessage = "Removida da lista \"${targetList.name}\".") }
            } else {
                socialRepository.addRecipeToList(userId, listId, recipeId)
                _uiState.update { it.copy(userMessage = "Guardada na lista \"${targetList.name}\"!") }
            }
        }
    }

    fun createListAndSaveRecipe(listName: String, recipeId: String) {
        val userId = sessionManager.currentSession.userId ?: return
        val trimmed = listName.trim()
        if (trimmed.isBlank() || trimmed.equals("Todas", ignoreCase = true)) {
            _uiState.update { it.copy(userMessage = "Escolhe um nome válido para a lista.") }
            return
        }
        viewModelScope.launch {
            socialRepository.createFavoriteList(userId, trimmed).onSuccess { created ->
                socialRepository.addRecipeToList(userId, created.id, recipeId)
                _uiState.update {
                    it.copy(userMessage = "Lista \"$trimmed\" criada e receita guardada!")
                }
            }.onFailure {
                _uiState.update { it.copy(userMessage = "Não foi possível criar a lista.") }
            }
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
                    rebuildFeedItemsFromCache(reshuffle = false)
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
                    rebuildFeedItemsFromCache(reshuffle = false)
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
                rebuildFeedItemsFromCache(reshuffle = false)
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
        onRecipeViewed(item.recipe.id)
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
        recomputeFeedOrderAndFilters(reshuffle = true)
    }

    fun resetFilters() {
        _uiState.update {
            it.copy(
                filterState = FeedFilterState(),
                isFilterSheetOpen = false
            )
        }
        recomputeFeedOrderAndFilters(reshuffle = true)
    }

    // --- Amigos (APENAS seguimento mútuo) ---
    fun setFriendsSheetOpen(open: Boolean) {
        if (open) {
            val userId = sessionManager.currentSession.userId
            if (_uiState.value.isGuest || userId.isNullOrBlank()) {
                notifyGuestRestriction("ver a tua lista de amigos mútuos")
                return
            }
            loadUserSocialContext(userId)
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

    // --- Partilha Direta de Receita com Amigos Mútuos ---
    fun openShareDialog(item: FeedRecipeItem) {
        val userId = sessionManager.currentSession.userId
        if (_uiState.value.isGuest || userId.isNullOrBlank()) {
            notifyGuestRestriction("partilhar receitas com amigos")
            return
        }
        viewModelScope.launch {
            userRepository.getFriends(userId).onSuccess { mutualFriends ->
                val recipients = mutualFriends.map { u ->
                    FeedFriend(
                        id = u.id,
                        displayName = u.displayName,
                        username = u.username,
                        bio = u.bio,
                        avatarUrl = u.avatarUrl,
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
