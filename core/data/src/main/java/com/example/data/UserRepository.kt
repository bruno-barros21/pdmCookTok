package com.example.data

import com.example.model.User
import com.example.network.AuthRequestDto
import com.example.network.CookTokApi
import com.example.network.FollowRequestDto
import com.example.network.UpdateUserProfileRequestDto
import com.example.network.toDomain
import javax.inject.Inject
import javax.inject.Singleton

interface UserRepository {
    suspend fun login(username: String, password: String): Result<User>
    suspend fun register(
        username: String,
        displayName: String,
        password: String,
        bio: String = "",
        preferredCategories: List<String> = listOf("Prato Principal", "Massas")
    ): Result<User>
    suspend fun searchUsers(query: String, requesterId: String? = null): Result<List<User>>
    suspend fun getUserProfile(userId: String, requesterId: String? = null): Result<User>
    suspend fun updateUserProfile(
        userId: String,
        displayName: String,
        username: String,
        bio: String,
        preferredCategories: List<String>? = null
    ): Result<User>
    suspend fun getFriends(userId: String): Result<List<User>>
    suspend fun followUser(followerId: String, targetUserId: String): Result<User>
    suspend fun unfollowUser(followerId: String, targetUserId: String): Result<User>
}

@Singleton
class NetworkUserRepository @Inject constructor(
    private val cookTokApi: CookTokApi,
    private val sessionManager: SessionManager
) : UserRepository {

    override suspend fun login(username: String, password: String): Result<User> = runCatching {
        val response = cookTokApi.login(AuthRequestDto(username = username, password = password))
        val user = response.user.toDomain()
        sessionManager.setAuthenticatedUser(user, response.token)
        user
    }

    override suspend fun register(
        username: String,
        displayName: String,
        password: String,
        bio: String,
        preferredCategories: List<String>
    ): Result<User> = runCatching {
        val response = cookTokApi.register(
            AuthRequestDto(
                username = username,
                displayName = displayName,
                password = password,
                bio = bio,
                preferredCategories = preferredCategories
            )
        )
        val user = response.user.toDomain()
        sessionManager.setAuthenticatedUser(user, response.token)
        user
    }

    override suspend fun searchUsers(query: String, requesterId: String?): Result<List<User>> = runCatching {
        cookTokApi.searchUsers(query = query, requesterId = requesterId).map { it.toDomain() }
    }

    override suspend fun getUserProfile(userId: String, requesterId: String?): Result<User> = runCatching {
        val user = cookTokApi.fetchUserProfile(userId = userId, requesterId = requesterId).toDomain()
        sessionManager.updateUserProfile(user)
        user
    }

    override suspend fun updateUserProfile(
        userId: String,
        displayName: String,
        username: String,
        bio: String,
        preferredCategories: List<String>?
    ): Result<User> = runCatching {
        val user = cookTokApi.updateUserProfile(
            userId = userId,
            request = UpdateUserProfileRequestDto(
                displayName = displayName,
                username = username,
                bio = bio,
                preferredCategories = preferredCategories
            )
        ).toDomain()
        sessionManager.updateUserProfile(user)
        user
    }

    override suspend fun getFriends(userId: String): Result<List<User>> = runCatching {
        cookTokApi.fetchUserFriends(userId).map { it.toDomain() }
    }

    override suspend fun followUser(followerId: String, targetUserId: String): Result<User> = runCatching {
        cookTokApi.followUser(followerId, FollowRequestDto(targetUserId)).toDomain()
    }

    override suspend fun unfollowUser(followerId: String, targetUserId: String): Result<User> = runCatching {
        cookTokApi.unfollowUser(followerId, targetUserId).toDomain()
    }
}
