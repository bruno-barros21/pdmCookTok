package com.example.profile

import com.example.model.DirectMessage
import com.example.model.FavoriteList
import com.example.model.Recipe

data class UserProfileData(
    val id: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarUrl: String? = null,
    val preferredCategories: List<String> = emptyList(),
    val followersCount: Int = 0,
    val followingCount: Int = 0
)

data class FriendProfile(
    val id: String,
    val displayName: String,
    val username: String,
    val bio: String,
    val avatarUrl: String? = null,
    val followersCount: Int,
    val followingCount: Int,
    val publishedRecipes: List<Recipe> = emptyList()
)

data class CreatorStats(
    val totalViews: Int = 0,
    val totalLikes: Int = 0,
    val totalComments: Int = 0,
    val averageRating: Float = 0f,
    val degraded: Boolean = false,
    /** Mapa de estrelas (0 a 5) para o número de avaliações recebidas */
    val ratingHistogram: Map<Int, Int> = mapOf(
        5 to 0,
        4 to 0,
        3 to 0,
        2 to 0,
        1 to 0,
        0 to 0
    )
)

data class ProfileUiState(
    val isGuest: Boolean = true,
    val isLoading: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val user: UserProfileData = UserProfileData(),
    /** Tab ativo: 0 = Receitas & Stats, 1 = Favoritos, 2 = Amigos, 3 = Mensagens */
    val selectedTab: Int = 0,
    val isEditingProfile: Boolean = false,
    val createdRecipes: List<Recipe> = emptyList(),
    val allFavoriteRecipes: List<Recipe> = emptyList(),
    val customFavoriteLists: List<FavoriteList> = emptyList(),
    val selectedFavoriteListId: String? = null, // null = "Todas"
    val friends: List<FriendProfile> = emptyList(),
    val inspectedFriend: FriendProfile? = null,
    val recipeToShare: Recipe? = null,
    val friendToShareWith: FriendProfile? = null,
    val recipeForListAssignment: Recipe? = null,
    val stats: CreatorStats = CreatorStats(),
    val messages: List<DirectMessage> = emptyList(),
    val userMessage: String? = null
)

val profileInterestCategories = listOf(
    "Prato Principal",
    "Massas",
    "Tradicional",
    "Rápidas & Snacks",
    "Sobremesas",
    "Vegetariano"
)
