package com.example.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SessionManager
import com.example.data.SocialRepository
import com.example.data.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChatListViewModel @Inject constructor(
    private val socialRepository: SocialRepository,
    private val userRepository: UserRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ChatListUiState(isGuest = sessionManager.currentSession.isGuest)
    )
    val uiState: StateFlow<ChatListUiState> = _uiState.asStateFlow()

    init {
        observeSession()
    }

    private fun observeSession() {
        viewModelScope.launch {
            sessionManager.session.collect { session ->
                if (session.isGuest || session.userId.isNullOrBlank()) {
                    _uiState.value = ChatListUiState(isGuest = true)
                } else {
                    _uiState.update { it.copy(isGuest = false) }
                    refreshConversations(session.userId!!)
                }
            }
        }
    }

    fun refreshConversations(userId: String = sessionManager.currentSession.userId.orEmpty()) {
        if (userId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val friendsList = userRepository.getFriends(userId)
                .getOrDefault(emptyList())
                .map { u ->
                    ChatFriend(
                        id = u.id,
                        displayName = u.displayName,
                        username = u.username,
                        avatarUrl = u.avatarUrl
                    )
                }
            val friendsById = friendsList.associateBy { it.id }.toMutableMap()

            val messagesResult = socialRepository.getMessages(userId)
            val allMessages = messagesResult.getOrDefault(emptyList())

            val groupedByPeer = allMessages.groupBy { msg ->
                if (msg.senderId == userId) msg.recipientId else msg.senderId
            }.filterKeys { it.isNotBlank() && it != userId }

            // Carrega perfis de interlocutores que não estejam na lista atual de amigos mútuos
            groupedByPeer.keys.forEach { peerId ->
                if (!friendsById.containsKey(peerId)) {
                    userRepository.getUserProfile(peerId, requesterId = userId).onSuccess { u ->
                        friendsById[peerId] = ChatFriend(
                            id = u.id,
                            displayName = u.displayName,
                            username = u.username,
                            avatarUrl = u.avatarUrl
                        )
                    }
                }
            }

            val summaries = groupedByPeer.map { (peerId, msgs) ->
                val sorted = msgs.sortedByDescending { it.createdAt }
                val latest = sorted.first()
                val peer = friendsById[peerId]
                val incomingMsg = sorted.firstOrNull { it.senderId == peerId }

                val displayName = peer?.displayName?.takeIf { it.isNotBlank() }
                    ?: incomingMsg?.senderName?.takeIf { it.isNotBlank() }
                    ?: peerId
                val username = peer?.username?.takeIf { it.isNotBlank() }
                    ?: incomingMsg?.senderUsername?.takeIf { it.isNotBlank() }
                    ?: peerId

                val unreadCount = msgs.count { it.recipientId == userId && !it.isRead }

                ConversationSummary(
                    peerId = peerId,
                    displayName = displayName,
                    username = username,
                    avatarUrl = peer?.avatarUrl,
                    lastMessageText = latest.text,
                    lastRecipeTitle = latest.recipeTitle,
                    lastMessageTimestamp = latest.createdAt,
                    isLastMessageFromMe = latest.senderId == userId,
                    unreadCount = unreadCount
                )
            }.sortedByDescending { it.lastMessageTimestamp }

            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    mutualFriends = friendsList,
                    conversations = summaries,
                    userMessage = if (messagesResult.isFailure && summaries.isEmpty()) {
                        "Não foi possível carregar as conversas (social-service indisponível)."
                    } else {
                        state.userMessage
                    }
                )
            }
        }
    }

    fun openNewChatPicker() {
        val userId = sessionManager.currentSession.userId
        if (_uiState.value.isGuest || userId.isNullOrBlank()) return
        _uiState.update { it.copy(isNewChatPickerOpen = true) }
        viewModelScope.launch {
            userRepository.getFriends(userId).onSuccess { friends ->
                _uiState.update { state ->
                    state.copy(
                        mutualFriends = friends.map { u ->
                            ChatFriend(
                                id = u.id,
                                displayName = u.displayName,
                                username = u.username,
                                avatarUrl = u.avatarUrl
                            )
                        }
                    )
                }
            }
        }
    }

    fun closeNewChatPicker() {
        _uiState.update { it.copy(isNewChatPickerOpen = false) }
    }

    fun clearUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }
}
