package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.User
import com.example.network.AuthRequestDto
import com.example.network.CookTokApi
import com.example.network.FollowRequestDto
import com.example.network.MediaPartFactory
import com.example.network.NetworkConfig
import com.example.network.NetworkErrorParser
import com.example.network.UpdateUserProfileRequestDto
import com.example.network.toDomain
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
        avatarUrl: String? = null,
        preferredCategories: List<String>? = null
    ): Result<User>
    suspend fun uploadProfilePhoto(uriString: String, userId: String): Result<String>
    suspend fun getFriends(userId: String): Result<List<User>>
    suspend fun getFollowing(userId: String): Result<List<User>>
    suspend fun followUser(followerId: String, targetUserId: String): Result<User>
    suspend fun unfollowUser(followerId: String, targetUserId: String): Result<User>
}

@Singleton
class NetworkUserRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cookTokApi: CookTokApi,
    private val sessionManager: SessionManager
) : UserRepository {

    override suspend fun login(username: String, password: String): Result<User> = runCatching {
        val response = cookTokApi.login(AuthRequestDto(username = username, password = password))
        val user = response.user.toDomain()
        sessionManager.setAuthenticatedUser(user, response.token)
        user
    }.recoverCatching { err ->
        throw IllegalStateException(NetworkErrorParser.toReadableMessage(err), err)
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
    }.recoverCatching { err ->
        throw IllegalStateException(NetworkErrorParser.toReadableMessage(err), err)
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
        avatarUrl: String?,
        preferredCategories: List<String>?
    ): Result<User> = runCatching {
        val user = cookTokApi.updateUserProfile(
            userId = userId,
            request = UpdateUserProfileRequestDto(
                displayName = displayName,
                username = username,
                bio = bio,
                avatarUrl = avatarUrl,
                preferredCategories = preferredCategories
            )
        ).toDomain()
        sessionManager.updateUserProfile(user)
        user
    }.recoverCatching { err ->
        throw IllegalStateException(NetworkErrorParser.toReadableMessage(err), err)
    }

    override suspend fun uploadProfilePhoto(uriString: String, userId: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
                val ext = when {
                    mimeType.contains("png") -> ".png"
                    mimeType.contains("webp") -> ".webp"
                    else -> ".jpg"
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Não foi possível ler a imagem selecionada.")
                val fileName = "avatar_${userId}_${System.currentTimeMillis()}$ext"
                val uploaded = MediaPartFactory.uploadMediaBytes(
                    api = cookTokApi,
                    bytes = bytes,
                    fileName = fileName,
                    mimeType = mimeType,
                    ownerId = userId
                )
                NetworkConfig.resolveMediaUrl(uploaded.url) ?: uploaded.url
            }
        }

    override suspend fun getFriends(userId: String): Result<List<User>> = runCatching {
        cookTokApi.fetchUserFriends(userId).map { it.toDomain() }
    }

    override suspend fun getFollowing(userId: String): Result<List<User>> = runCatching {
        cookTokApi.fetchUserFollowing(userId).map { it.toDomain() }
    }

    override suspend fun followUser(followerId: String, targetUserId: String): Result<User> = runCatching {
        cookTokApi.followUser(followerId, FollowRequestDto(targetUserId)).toDomain()
    }

    override suspend fun unfollowUser(followerId: String, targetUserId: String): Result<User> = runCatching {
        cookTokApi.unfollowUser(followerId, targetUserId).toDomain()
    }
}
