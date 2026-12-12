package com.example.chat

import com.example.model.DirectMessage
import com.example.model.Recipe

data class ChatFriend(
    val id: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String? = null
)

data class ConversationSummary(
    val peerId: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String? = null,
    val lastMessageText: String,
    val lastRecipeTitle: String? = null,
    val lastMessageTimestamp: Long,
    val isLastMessageFromMe: Boolean,
    val unreadCount: Int = 0
)

data class ChatListUiState(
    val isGuest: Boolean = true,
    val isLoading: Boolean = false,
    val conversations: List<ConversationSummary> = emptyList(),
    val mutualFriends: List<ChatFriend> = emptyList(),
    val isNewChatPickerOpen: Boolean = false,
    val userMessage: String? = null
)

data class ChatThreadUiState(
    val peerId: String = "",
    val peerDisplayName: String = "",
    val peerUsername: String = "",
    val peerAvatarUrl: String? = null,
    val currentUserId: String = "",
    val messages: List<DirectMessage> = emptyList(),
    val draftText: String = "",
    val isLoading: Boolean = true,
    val isSending: Boolean = false,
    val isRecipePickerOpen: Boolean = false,
    val shareableRecipes: List<Recipe> = emptyList(),
    val userMessage: String? = null
)
