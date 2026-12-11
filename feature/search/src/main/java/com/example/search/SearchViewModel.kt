package com.example.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RecipeRepository
import com.example.data.SessionManager
import com.example.data.UserRepository
import com.example.model.Recipe
import com.example.model.User
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val recipeRepository: RecipeRepository,
    private val userRepository: UserRepository,
    private val sessionManager: SessionManager,
    private val searchHistoryStore: SearchHistoryStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SearchUiState(recentSearches = searchHistoryStore.load())
    )
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var allRecipesCache: List<Recipe> = emptyList()
    private var allEnrichedRecipes: List<SearchRecipeItem> = emptyList()
    private var fetchedUsers: List<User> = emptyList()
    private var remoteSearchJob: Job? = null
    private var remoteRecipeJob: Job? = null
    private val viewedInSession = mutableSetOf<String>()

    init {
        observeRepositoryData()
        viewModelScope.launch {
            recipeRepository.refreshFeed()
        }
    }

    private fun observeRepositoryData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            recipeRepository.observeFeed().collect { recipes ->
                allRecipesCache = recipes
                allEnrichedRecipes = recipes.map { enrichRecipe(it) }

                val dynamicIngredients = allEnrichedRecipes
                    .flatMap { it.ingredientNames }
                    .map { it.substringBefore(" (").trim().replaceFirstChar { c -> c.uppercase() } }
                    .filter { it.isNotBlank() }

                val mergedPantry = (defaultPantryIngredients() + dynamicIngredients)
                    .distinctBy { it.lowercase() }
                    .sorted()

                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        availableIngredients = mergedPantry
                    )
                }
                recomputeResults()
            }
        }
    }

    private fun fetchUsersFromBackend(query: String) {
        remoteSearchJob?.cancel()
        val normalized = query.trim().removePrefix("@").trim()
        if (normalized.isBlank()) {
            fetchedUsers = emptyList()
            recomputeResults()
            return
        }
        remoteSearchJob = viewModelScope.launch {
            val requesterId = sessionManager.currentSession.userId
            userRepository.searchUsers(query = normalized, requesterId = requesterId)
                .onSuccess { users ->
                    if (_uiState.value.hasActiveUserQuery) {
                        fetchedUsers = users
                        recomputeResults()
                    }
                }
        }
    }

    private fun triggerRemoteInventorySearch() {
        remoteRecipeJob?.cancel()
        val state = _uiState.value
        if (!state.hasActiveRecipeCriteria) {
            _uiState.update { it.copy(recipeResults = emptyList()) }
            return
        }
        val sortParam = when (state.filters.sortBy) {
            RecipeSortOption.HIGHEST_RATING -> "rating"
            RecipeSortOption.MOST_LIKED -> "popular"
            RecipeSortOption.SHORTEST_DURATION -> "duration"
            else -> "recent"
        }
        remoteRecipeJob = viewModelScope.launch {
            recipeRepository.searchByInventory(
                query = state.query.trim(),
                ingredients = state.selectedInventoryIngredients.toList(),
                maxDurationMinutes = state.filters.maxDurationMinutes,
                difficulties = state.filters.selectedDifficulties.toList(),
                categories = state.filters.selectedCategories.toList(),
                sortBy = sortParam
            ).onSuccess { remoteMatches ->
                if (_uiState.value.hasActiveRecipeCriteria) {
                    val enriched = remoteMatches.map { enrichRecipe(it) }
                    _uiState.update { it.copy(recipeResults = enriched) }
                }
            }
        }
    }

    private fun enrichRecipe(recipe: Recipe): SearchRecipeItem {
        val ingredientNames = recipe.ingredients.map { it.name.trim() }.filter { it.isNotBlank() }
        return SearchRecipeItem(
            recipe = recipe,
            authorName = recipe.authorUsername.ifBlank { recipe.authorName },
            category = recipe.category.ifBlank { "Prato Principal" },
            rating = recipe.averageRating,
            likesCount = recipe.likesCount,
            ingredientNames = ingredientNames
        )
    }

    // --- Seletor Prévio (Receitas vs. Utilizadores) ---
    fun selectSearchTarget(target: SearchTarget) {
        _uiState.update { it.copy(searchTarget = target) }
        if (target == SearchTarget.USERS) {
            fetchUsersFromBackend(_uiState.value.query.trim())
        }
        recomputeResults()
    }

    // --- Barra de Pesquisa (Lupa) ---
    fun activateSearchBar(active: Boolean) {
        _uiState.update { it.copy(isSearchActive = active) }
    }

    fun onQueryChanged(newQuery: String) {
        _uiState.update { it.copy(query = newQuery, isSearchActive = true) }
        if (_uiState.value.searchTarget == SearchTarget.USERS) {
            fetchUsersFromBackend(newQuery.trim())
        }
        recomputeResults()
    }

    fun clearQuery() {
        _uiState.update { it.copy(query = "") }
        if (_uiState.value.searchTarget == SearchTarget.USERS) {
            fetchUsersFromBackend("")
        }
        recomputeResults()
    }

    fun submitSearch(queryText: String = _uiState.value.query) {
        val clean = queryText.trim()
        val currentTarget = _uiState.value.searchTarget

        if (clean.isNotBlank()) {
            val newEntry = RecentSearchItem(query = clean, target = currentTarget)
            var updatedHistory: List<RecentSearchItem> = emptyList()
            _uiState.update { state ->
                updatedHistory = (listOf(newEntry) + state.recentSearches.filterNot {
                    it.query.equals(clean, ignoreCase = true) && it.target == currentTarget
                }).take(8)
                state.copy(query = clean, recentSearches = updatedHistory)
            }
            searchHistoryStore.save(updatedHistory)
        }

        if (currentTarget == SearchTarget.USERS) {
            fetchUsersFromBackend(clean)
        } else if (_uiState.value.hasActiveRecipeCriteria) {
            triggerRemoteInventorySearch()
        }
        recomputeResults()
    }

    // --- Histórico de Pesquisas (Recentes) ---
    fun applyRecentSearch(item: RecentSearchItem) {
        _uiState.update {
            it.copy(
                searchTarget = item.target,
                query = item.query,
                isSearchActive = true
            )
        }
        submitSearch(item.query)
    }

    fun removeRecentSearch(item: RecentSearchItem) {
        var updatedHistory: List<RecentSearchItem> = emptyList()
        _uiState.update { state ->
            updatedHistory = state.recentSearches - item
            state.copy(recentSearches = updatedHistory)
        }
        searchHistoryStore.save(updatedHistory)
    }

    fun clearRecentSearches() {
        _uiState.update { it.copy(recentSearches = emptyList()) }
        searchHistoryStore.save(emptyList())
    }

    // --- Botão Inventário ---
    fun setInventoryOpen(open: Boolean) {
        _uiState.update { it.copy(isInventoryOpen = open) }
    }

    fun toggleInventoryIngredient(ingredient: String) {
        _uiState.update { state ->
            val current = state.selectedInventoryIngredients
            val existingMatch = current.firstOrNull { it.equals(ingredient, ignoreCase = true) }
            val updated = if (existingMatch != null) current - existingMatch else current + ingredient
            state.copy(
                searchTarget = SearchTarget.RECIPES,
                selectedInventoryIngredients = updated
            )
        }
        recomputeResults()
        triggerRemoteInventorySearch()
    }

    fun addCustomIngredientToInventory(ingredient: String) {
        val clean = ingredient.trim().replaceFirstChar { it.uppercase() }
        if (clean.isBlank()) return

        _uiState.update { state ->
            val updatedPantry = if (state.availableIngredients.none { it.equals(clean, ignoreCase = true) }) {
                (state.availableIngredients + clean).sorted()
            } else {
                state.availableIngredients
            }
            val updatedSelected = if (state.selectedInventoryIngredients.none { it.equals(clean, ignoreCase = true) }) {
                state.selectedInventoryIngredients + clean
            } else {
                state.selectedInventoryIngredients
            }
            state.copy(
                searchTarget = SearchTarget.RECIPES,
                availableIngredients = updatedPantry,
                selectedInventoryIngredients = updatedSelected
            )
        }
        recomputeResults()
        triggerRemoteInventorySearch()
    }

    fun clearInventory() {
        _uiState.update { it.copy(selectedInventoryIngredients = emptySet()) }
        recomputeResults()
    }

    // --- Filtros ---
    fun setFiltersOpen(open: Boolean) {
        _uiState.update { it.copy(isFiltersOpen = open) }
    }

    fun updateFilters(newFilters: SearchFilters) {
        _uiState.update {
            it.copy(
                searchTarget = SearchTarget.RECIPES,
                filters = newFilters
            )
        }
        recomputeResults()
        triggerRemoteInventorySearch()
    }

    fun resetFilters() {
        _uiState.update { it.copy(filters = SearchFilters()) }
        recomputeResults()
    }

    // --- Detalhes ---
    fun openRecipeDetail(item: SearchRecipeItem) {
        _uiState.update { it.copy(selectedRecipeForDetail = item) }
        val currentUserId = sessionManager.currentSession.userId
        if (!currentUserId.isNullOrBlank() && item.recipe.authorId == currentUserId) {
            return
        }
        val sessionViewKey = "${currentUserId ?: "guest"}:${item.recipe.id}"
        if (sessionViewKey !in viewedInSession) {
            viewedInSession.add(sessionViewKey)
            viewModelScope.launch {
                recipeRepository.registerView(item.recipe.id)
            }
        }
    }

    fun closeRecipeDetail() {
        _uiState.update { it.copy(selectedRecipeForDetail = null) }
    }

    fun openUserDetail(user: SearchableUser) {
        _uiState.update { it.copy(selectedUserForDetail = user) }
    }

    fun closeUserDetail() {
        _uiState.update { it.copy(selectedUserForDetail = null) }
    }

    private fun recomputeResults() {
        val state = _uiState.value
        val q = state.query.trim()
        val userQuery = q.removePrefix("@").trim()

        // 1. Utilizadores: só pesquisa e mostra resultados se houver texto escrito (nome ou @username)
        val filteredUsers = if (!state.hasActiveUserQuery || userQuery.isBlank()) {
            emptyList()
        } else {
            val usersSource = if (fetchedUsers.isNotEmpty()) {
                fetchedUsers.map { u ->
                    SearchableUser(
                        id = u.id,
                        displayName = u.displayName,
                        username = u.username,
                        bio = u.bio,
                        avatarUrl = u.avatarUrl,
                        followersCount = u.followersCount,
                        publishedRecipes = allRecipesCache.filter { it.authorId == u.id }
                    )
                }
            } else {
                allRecipesCache.groupBy { it.authorId }.map { (authorId, authored) ->
                    val first = authored.first()
                    SearchableUser(
                        id = authorId,
                        displayName = first.authorName,
                        username = first.authorUsername.ifBlank { authorId },
                        bio = "Chef CookTok",
                        avatarUrl = null,
                        followersCount = 0,
                        publishedRecipes = authored
                    )
                }
            }

            usersSource.filter { user ->
                user.displayName.contains(userQuery, ignoreCase = true) ||
                    user.username.contains(userQuery, ignoreCase = true)
            }
        }

        // 2. Receitas: só apresenta conteúdo quando pelo menos 1 critério está ativo (título/texto, inventário ou filtros)
        val sortedRecipes = if (!state.hasActiveRecipeCriteria) {
            emptyList()
        } else {
            val filteredRecipes = allEnrichedRecipes.filter { item ->
                val recipe = item.recipe

                val matchesQuery = q.isBlank() ||
                    recipe.title.contains(q, ignoreCase = true) ||
                    item.category.contains(q, ignoreCase = true) ||
                    item.authorName.contains(q, ignoreCase = true) ||
                    item.ingredientNames.any { it.contains(q, ignoreCase = true) }

                val matchesInventory = state.selectedInventoryIngredients.all { requiredIng ->
                    item.ingredientNames.any { recipeIng ->
                        recipeIng.contains(requiredIng, ignoreCase = true)
                    } || recipe.title.contains(requiredIng, ignoreCase = true)
                }

                val maxDur = state.filters.maxDurationMinutes
                val matchesDuration = maxDur == null || recipe.durationMinutes <= maxDur

                val difficultyLabel = when (recipe.difficulty.name) {
                    "EASY" -> "Fácil"
                    "MEDIUM" -> "Média"
                    "HARD" -> "Difícil"
                    else -> recipe.difficulty.name
                }
                val matchesDifficulty = state.filters.selectedDifficulties.isEmpty() ||
                    state.filters.selectedDifficulties.any { diff ->
                        recipe.difficulty.name.equals(diff, ignoreCase = true) ||
                            difficultyLabel.equals(diff, ignoreCase = true)
                    }

                val matchesCategory = state.filters.selectedCategories.isEmpty() ||
                    state.filters.selectedCategories.any { cat ->
                        item.category.equals(cat, ignoreCase = true)
                    }

                matchesQuery && matchesInventory && matchesDuration && matchesDifficulty && matchesCategory
            }

            when (state.filters.sortBy) {
                RecipeSortOption.RELEVANCE -> filteredRecipes
                RecipeSortOption.HIGHEST_RATING -> filteredRecipes.sortedByDescending { it.rating }
                RecipeSortOption.MOST_LIKED -> filteredRecipes.sortedByDescending { it.likesCount }
                RecipeSortOption.SHORTEST_DURATION -> filteredRecipes.sortedBy { it.recipe.durationMinutes }
                RecipeSortOption.NEWEST -> filteredRecipes.sortedByDescending { it.recipe.createdAt }
            }
        }

        _uiState.update {
            it.copy(
                recipeResults = sortedRecipes,
                userResults = filteredUsers
            )
        }
    }
}
