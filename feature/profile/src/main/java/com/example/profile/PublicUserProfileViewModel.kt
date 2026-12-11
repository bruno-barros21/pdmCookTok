package com.example.profile

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RecipeRepository
import com.example.data.SessionManager
import com.example.data.UserRepository
import com.example.model.Recipe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PublicUserProfileUiState(
    val userId: String = "",
    val isLoading: Boolean = true,
    val isGuest: Boolean = true,
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarUrl: String? = null,
    val isFollowing: Boolean = false,
    val isFollowBusy: Boolean = false,
    val recipes: List<Recipe> = emptyList(),
    val userMessage: String? = null
)

@HiltViewModel
class PublicUserProfileViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val userRepository: UserRepository,
    private val recipeRepository: RecipeRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val targetUserId: String = savedStateHandle.get<String>("userId").orEmpty()

    private val _uiState = MutableStateFlow(
        PublicUserProfileUiState(
            userId = targetUserId,
            isGuest = sessionManager.currentSession.isGuest
        )
    )
    val uiState: StateFlow<PublicUserProfileUiState> = _uiState.asStateFlow()

    init {
        observeSession()
        observeUserRecipes()
        loadPublicProfile()
    }

    private fun observeSession() {
        viewModelScope.launch {
            sessionManager.session.collect { session ->
                _uiState.update { it.copy(isGuest = session.isGuest) }
            }
        }
    }

    private fun observeUserRecipes() {
        viewModelScope.launch {
            recipeRepository.observeFeed().collect { allRecipes ->
                val authored = allRecipes
                    .filter { it.authorId == targetUserId }
                    .sortedByDescending { it.createdAt }

                _uiState.update { state ->
                    val fallbackName = state.displayName.ifBlank {
                        authored.firstOrNull()?.authorName.orEmpty()
                    }
                    val fallbackUsername = state.username.ifBlank {
                        authored.firstOrNull()?.authorUsername.orEmpty()
                    }
                    state.copy(
                        displayName = fallbackName,
                        username = fallbackUsername,
                        recipes = authored
                    )
                }
            }
        }
    }

    fun loadPublicProfile() {
        if (targetUserId.isBlank()) {
            _uiState.update { it.copy(isLoading = false) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val requesterId = sessionManager.currentSession.userId
            recipeRepository.refreshFeed(userId = requesterId)

            userRepository.getUserProfile(
                userId = targetUserId,
                requesterId = requesterId
            ).onSuccess { user ->
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        displayName = user.displayName,
                        username = user.username,
                        bio = user.bio,
                        avatarUrl = user.avatarUrl,
                        isFollowing = user.isFollowing
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun toggleFollow() {
        val currentUserId = sessionManager.currentSession.userId
        if (_uiState.value.isGuest || currentUserId.isNullOrBlank()) {
            _uiState.update { it.copy(userMessage = "Inicia sessão para seguir este utilizador.") }
            return
        }
        if (targetUserId.isBlank() || targetUserId == currentUserId || _uiState.value.isFollowBusy) {
            return
        }

        val currentlyFollowing = _uiState.value.isFollowing
        viewModelScope.launch {
            _uiState.update { it.copy(isFollowBusy = true) }
            val result = if (currentlyFollowing) {
                userRepository.unfollowUser(currentUserId, targetUserId)
            } else {
                userRepository.followUser(currentUserId, targetUserId)
            }

            result.onSuccess {
                val handle = _uiState.value.username.ifBlank { targetUserId }
                _uiState.update {
                    it.copy(
                        isFollowing = !currentlyFollowing,
                        isFollowBusy = false,
                        userMessage = if (currentlyFollowing) {
                            "Deixaste de seguir @$handle."
                        } else {
                            "Agora segues @$handle!"
                        }
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isFollowBusy = false,
                        userMessage = "Não foi possível atualizar o seguimento (user-service indisponível)."
                    )
                }
            }
        }
    }

    fun clearUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }
}
