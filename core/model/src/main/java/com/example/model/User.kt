package com.example.model

data class User(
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

data class FavoriteList(
    val id: String,
    val name: String,
    val recipeIds: List<String> = emptyList()
)

data class UserDashboardStats(
    val totalViews: Int = 0,
    val totalLikes: Int = 0,
    val totalComments: Int = 0,
    val averageRating: Float = 0f,
    val ratingsHistogram: Map<Int, Int> = emptyMap(), // Estrelas (0..5) -> Quantidade
    val degraded: Boolean = false
)

data class DirectMessage(
    val id: String,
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

data class UserSession(
    val isGuest: Boolean = true,
    val userId: String? = null,
    val username: String? = null,
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val token: String? = null,
    val preferredCategories: List<String> = emptyList()
)
