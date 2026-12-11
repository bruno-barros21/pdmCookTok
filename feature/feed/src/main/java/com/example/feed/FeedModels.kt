package com.example.feed

import com.example.model.FavoriteList
import com.example.model.Recipe
import java.util.UUID

enum class FeedSortMode(val label: String) {
    COOKTOK_ALGORITHM("Para Ti"),
    HIGHEST_RATING("Melhor Rating"),
    MOST_LIKED("Mais Gostos"),
    MOST_VIEWED("Mais Vistas"),
    NEWEST("Mais Recentes")
}

data class FeedComment(
    val id: String = UUID.randomUUID().toString(),
    val authorUsername: String,
    val text: String,
    val timestampLabel: String
)

data class FeedFriend(
    val id: String,
    val displayName: String,
    val username: String,
    val bio: String,
    val avatarUrl: String? = null,
    val followersCount: Int,
    val followingCount: Int,
    val publishedRecipes: List<Recipe> = emptyList()
)

data class FeedRecipeItem(
    val recipe: Recipe,
    val authorDisplayName: String,
    val authorUsername: String,
    val category: String,
    val description: String,
    val servings: Int,
    val ingredientNames: List<String>,
    val preparationSteps: List<String>,
    val viewsCount: Int,
    val likesCount: Int,
    val commentsCount: Int = 0,
    val isLikedByMe: Boolean = false,
    val isFavoriteByMe: Boolean = false,
    val averageRating: Float,
    val ratingsCount: Int,
    val myStarRating: Int? = null, // 0 a 5 estrelas atribuídas pelo utilizador
    val comments: List<FeedComment> = emptyList()
)

data class FeedFilterState(
    val minRating: Float? = null,
    val selectedCategory: String? = null,
    val maxDurationMinutes: Int? = null,
    val selectedDifficulty: String? = null,
    val sortMode: FeedSortMode = FeedSortMode.COOKTOK_ALGORITHM
) {
    val activeFiltersCount: Int
        get() = (if (minRating != null) 1 else 0) +
            (if (selectedCategory != null) 1 else 0) +
            (if (maxDurationMinutes != null) 1 else 0) +
            (if (selectedDifficulty != null) 1 else 0) +
            (if (sortMode != FeedSortMode.COOKTOK_ALGORITHM) 1 else 0)
}

data class FeedUiState(
    val isGuest: Boolean = true,
    val currentUserId: String? = null,
    val currentUsername: String? = null,
    val isLoading: Boolean = false,
    val isOfflineFallback: Boolean = false,
    val userPreferredCategories: Set<String> = emptySet(),
    val followedAuthorIds: Set<String> = emptySet(),
    val feedItems: List<FeedRecipeItem> = emptyList(),
    val filterState: FeedFilterState = FeedFilterState(),
    val isFilterSheetOpen: Boolean = false,
    val friends: List<FeedFriend> = emptyList(),
    val isFriendsSheetOpen: Boolean = false,
    val inspectedFriend: FeedFriend? = null,
    val selectedRecipeForDetails: FeedRecipeItem? = null,
    val selectedRecipeForComments: FeedRecipeItem? = null,
    val isLoadingComments: Boolean = false,
    val selectedRecipeForRating: FeedRecipeItem? = null,
    val selectedRecipeForShare: FeedRecipeItem? = null,
    val selectedRecipeForSave: FeedRecipeItem? = null,
    val customFavoriteLists: List<FavoriteList> = emptyList(),
    val userMessage: String? = null
)

val defaultFeedCategories = listOf(
    "Prato Principal",
    "Massas",
    "Tradicional",
    "Rápidas & Snacks",
    "Sobremesas",
    "Vegetariano"
)
