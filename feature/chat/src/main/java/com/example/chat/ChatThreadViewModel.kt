package com.example.chat

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RecipeRepository
import com.example.data.SessionManager
import com.example.data.SocialRepository
import com.example.data.UserRepository
import com.example.model.Recipe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChatThreadViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val socialRepository: SocialRepository,
    private val userRepository: UserRepository,
    private val recipeRepository: RecipeRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val peerId: String = savedStateHandle.get<String>("friendId").orEmpty()

    private val _uiState = MutableStateFlow(
        ChatThreadUiState(
            peerId = peerId,
            currentUserId = sessionManager.currentSession.userId.orEmpty()
        )
    )
    val uiState: StateFlow<ChatThreadUiState> = _uiState.asStateFlow()

    init {
        loadPeerProfile()
        observeShareableRecipes()
        refreshMessages(silent = false)
    }

    private fun loadPeerProfile() {
        if (peerId.isBlank()) return
        viewModelScope.launch {
            val requesterId = sessionManager.currentSession.userId
            userRepository.getUserProfile(peerId, requesterId = requesterId).onSuccess { user ->
                _uiState.update {
                    it.copy(
                        peerDisplayName = user.displayName,
                        peerUsername = user.username,
                        peerAvatarUrl = user.avatarUrl
                    )
                }
            }
        }
    }

    private fun observeShareableRecipes() {
        viewModelScope.launch {
            recipeRepository.observeFeed().collect { recipes ->
                val me = sessionManager.currentSession.userId
                val mineOrFav = recipes.filter { it.authorId == me || it.isFavorite }
                _uiState.update {
                    it.copy(shareableRecipes = if (mineOrFav.isNotEmpty()) mineOrFav else recipes)
                }
            }
        }
    }

    fun refreshMessages(silent: Boolean = false) {
        val currentUserId = sessionManager.currentSession.userId.orEmpty()
        if (peerId.isBlank() || currentUserId.isBlank()) {
            _uiState.update { it.copy(isLoading = false) }
            return
        }

        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, currentUserId = currentUserId) }
            }

            socialRepository.getConversationMessages(peerId).onSuccess { messages ->
                val hasUnreadIncoming = messages.any { it.senderId == peerId && !it.isRead }
                val fallbackPeerMsg = messages.lastOrNull { it.senderId == peerId }

                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        currentUserId = currentUserId,
                        peerDisplayName = state.peerDisplayName.ifBlank {
                            fallbackPeerMsg?.senderName.orEmpty()
                        },
                        peerUsername = state.peerUsername.ifBlank {
                            fallbackPeerMsg?.senderUsername.orEmpty()
                        },
                        messages = messages
                    )
                }

                if (hasUnreadIncoming) {
                    socialRepository.markConversationRead(peerId)
                }
            }.onFailure {
                if (!silent) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            userMessage = "Não foi possível carregar as mensagens (social-service indisponível)."
                        )
                    }
                }
            }
        }
    }

    fun onDraftChanged(value: String) {
        _uiState.update { it.copy(draftText = value) }
    }

    fun setRecipePickerOpen(open: Boolean) {
        _uiState.update { it.copy(isRecipePickerOpen = open) }
    }

    fun sendMessage() {
        val session = sessionManager.currentSession
        val senderId = session.userId
        val text = _uiState.value.draftText.trim()
        if (session.isGuest || senderId.isNullOrBlank() || peerId.isBlank() || text.isBlank() || _uiState.value.isSending) {
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true) }
            socialRepository.sendMessage(
                senderId = senderId,
                senderName = session.displayName ?: "Chef CookTok",
                senderUsername = session.username ?: senderId,
                recipientId = peerId,
                text = text
            ).onSuccess { saved ->
                _uiState.update { state ->
                    state.copy(
                        isSending = false,
                        draftText = "",
                        messages = state.messages + saved
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isSending = false,
                        userMessage = "Erro ao enviar mensagem (verifica a ligação ao servidor)."
                    )
                }
            }
        }
    }

    fun sendRecipe(recipe: Recipe) {
        val session = sessionManager.currentSession
        val senderId = session.userId
        if (session.isGuest || senderId.isNullOrBlank() || peerId.isBlank() || _uiState.value.isSending) {
            return
        }

        val caption = _uiState.value.draftText.trim().ifBlank { "Experimenta esta receita!" }
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, isRecipePickerOpen = false) }
            socialRepository.sendMessage(
                senderId = senderId,
                senderName = session.displayName ?: "Chef CookTok",
                senderUsername = session.username ?: senderId,
                recipientId = peerId,
                recipeId = recipe.id,
                recipeTitle = recipe.title,
                text = caption
            ).onSuccess { saved ->
                _uiState.update { state ->
                    state.copy(
                        isSending = false,
                        draftText = "",
                        messages = state.messages + saved
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isSending = false,
                        userMessage = "Erro ao partilhar receita na conversa."
                    )
                }
            }
        }
    }

    fun clearUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }
}
