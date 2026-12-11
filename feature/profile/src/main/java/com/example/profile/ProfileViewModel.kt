package com.example.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RecipeRepository
import com.example.data.SessionManager
import com.example.data.SocialRepository
import com.example.data.UserRepository
import com.example.model.Recipe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val recipeRepository: RecipeRepository,
    private val userRepository: UserRepository,
    private val socialRepository: SocialRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState(isGuest = sessionManager.currentSession.isGuest))
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private var allRecipesCache: List<Recipe> = emptyList()
    private var favoriteListsJob: Job? = null

    init {
        observeRecipes()
        observeSession()
    }

    private fun observeSession() {
        viewModelScope.launch {
            sessionManager.session.collect { session ->
                if (session.isGuest || session.userId.isNullOrBlank()) {
                    favoriteListsJob?.cancel()
                    _uiState.update {
                        ProfileUiState(isGuest = true)
                    }
                } else {
                    val userId = session.userId!!
                    val switchedUser = _uiState.value.user.id.isNotBlank() && _uiState.value.user.id != userId
                    _uiState.update { state ->
                        state.copy(
                            isGuest = false,
                            stats = if (switchedUser) CreatorStats() else state.stats,
                            user = state.user.copy(
                                id = userId,
                                username = session.username ?: state.user.username,
                                displayName = session.displayName ?: state.user.displayName,
                                avatarUrl = if (switchedUser) session.avatarUrl else (session.avatarUrl ?: state.user.avatarUrl),
                                preferredCategories = session.preferredCategories
                            )
                        )
                    }
                    observeFavoriteLists(userId)
                    refreshProfileBundle(userId)
                }
            }
        }
    }

    private fun observeRecipes() {
        viewModelScope.launch {
            recipeRepository.observeFeed().collect { allRecipes ->
                allRecipesCache = allRecipes
                val currentUserId = sessionManager.currentSession.userId
                if (!currentUserId.isNullOrBlank()) {
                    recomputeUserRecipes(allRecipes, currentUserId)
                }
            }
        }
    }

    private fun observeFavoriteLists(userId: String) {
        favoriteListsJob?.cancel()
        favoriteListsJob = viewModelScope.launch {
            socialRepository.observeFavoriteLists(userId).collect { lists ->
                _uiState.update { state ->
                    val listRecipeIds = lists.flatMap { it.recipeIds }.toSet()
                    val combinedFavorites = allRecipesCache.filter { it.isFavorite || it.id in listRecipeIds }
                    state.copy(
                        customFavoriteLists = lists,
                        allFavoriteRecipes = combinedFavorites
                    )
                }
            }
        }
    }

    private fun recomputeUserRecipes(allRecipes: List<Recipe>, currentUserId: String) {
        val mine = allRecipes.filter { it.authorId == currentUserId }
        val listRecipeIds = _uiState.value.customFavoriteLists.flatMap { it.recipeIds }.toSet()
        val favorites = allRecipes.filter { it.isFavorite || it.id in listRecipeIds }

        val localViews = mine.sumOf { it.viewsCount }
        _uiState.update { state ->
            state.copy(
                createdRecipes = mine,
                allFavoriteRecipes = favorites,
                stats = if (localViews > state.stats.totalViews) {
                    state.stats.copy(totalViews = localViews)
                } else {
                    state.stats
                },
                friends = state.friends.map { f ->
                    f.copy(publishedRecipes = allRecipes.filter { it.authorId == f.id })
                }
            )
        }
    }

    fun refreshProfileBundle(userId: String = sessionManager.currentSession.userId.orEmpty()) {
        if (userId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            recipeRepository.refreshFeed(userId = userId)

            userRepository.getUserProfile(userId).onSuccess { u ->
                _uiState.update { state ->
                    state.copy(
                        user = UserProfileData(
                            id = u.id,
                            displayName = u.displayName,
                            username = u.username,
                            bio = u.bio,
                            avatarUrl = u.avatarUrl,
                            preferredCategories = u.preferredCategories,
                            followersCount = u.followersCount,
                            followingCount = u.followingCount
                        )
                    )
                }
            }

            userRepository.getFriends(userId).onSuccess { friends ->
                val mapped = friends.map { u ->
                    FriendProfile(
                        id = u.id,
                        displayName = u.displayName,
                        username = u.username,
                        bio = u.bio,
                        avatarUrl = u.avatarUrl,
                        followersCount = u.followersCount,
                        followingCount = u.followingCount,
                        publishedRecipes = allRecipesCache.filter { it.authorId == u.id }
                    )
                }
                _uiState.update { it.copy(friends = mapped) }
            }

            socialRepository.refreshFavoriteLists(userId)

            val myRecipes = allRecipesCache.filter { it.authorId == userId }
            val myRecipeIds = myRecipes.map { it.id }
            val localTotalViews = myRecipes.sumOf { it.viewsCount }
            socialRepository.getCreatorStats(userId, fallbackRecipeIds = myRecipeIds).onSuccess { stats ->
                _uiState.update {
                    it.copy(
                        stats = CreatorStats(
                            totalViews = maxOf(stats.totalViews, localTotalViews),
                            totalLikes = stats.totalLikes,
                            totalComments = stats.totalComments,
                            averageRating = stats.averageRating,
                            degraded = stats.degraded,
                            ratingHistogram = (0..5).associateWith { star -> stats.ratingsHistogram[star] ?: 0 }
                        )
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        stats = it.stats.copy(
                            totalViews = maxOf(it.stats.totalViews, localTotalViews),
                            degraded = true
                        )
                    )
                }
            }

            socialRepository.getMessages(userId).onSuccess { messages ->
                _uiState.update { it.copy(messages = messages) }
            }

            recomputeUserRecipes(allRecipesCache, userId)
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    // --- Navegação entre Tabs ---
    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
        val userId = sessionManager.currentSession.userId
        if (!userId.isNullOrBlank() && (index == 0 || index == 3)) {
            refreshProfileBundle(userId)
        }
    }

    // --- Edição de Perfil + Interesses ---
    fun openEditProfile() {
        _uiState.update { it.copy(isEditingProfile = true) }
    }

    fun closeEditProfile() {
        _uiState.update { it.copy(isEditingProfile = false) }
    }

    fun saveProfileChanges(
        newDisplayName: String,
        newUsername: String,
        newBio: String,
        preferredCategories: List<String>
    ) {
        val userId = sessionManager.currentSession.userId ?: return
        val cleanName = newDisplayName.trim()
        val cleanUsername = newUsername.trim().removePrefix("@")

        if (cleanName.isBlank() || cleanUsername.isBlank()) {
            _uiState.update { it.copy(userMessage = "O nome e o @username não podem ficar vazios.") }
            return
        }

        viewModelScope.launch {
            userRepository.updateUserProfile(
                userId = userId,
                displayName = cleanName,
                username = cleanUsername,
                bio = newBio.trim(),
                preferredCategories = preferredCategories,
                avatarUrl = _uiState.value.user.avatarUrl
            ).onSuccess { updated ->
                _uiState.update { state ->
                    state.copy(
                        user = UserProfileData(
                            id = updated.id,
                            displayName = updated.displayName,
                            username = updated.username,
                            bio = updated.bio,
                            avatarUrl = updated.avatarUrl,
                            preferredCategories = updated.preferredCategories,
                            followersCount = updated.followersCount,
                            followingCount = updated.followingCount
                        ),
                        isEditingProfile = false,
                        userMessage = "Perfil atualizado no servidor!"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isEditingProfile = false,
                        userMessage = err.message ?: "Erro ao atualizar perfil (user-service offline)."
                    )
                }
            }
        }
    }

    // --- Foto de Perfil Customizável (Upload media-service + Persistência user-service) ---
    fun updateProfilePhotoFromUri(uriString: String) {
        val userId = sessionManager.currentSession.userId ?: return
        val currentUser = _uiState.value.user
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingAvatar = true) }
            val uploadResult = userRepository.uploadProfilePhoto(uriString, userId)
            val uploadedUrl = uploadResult.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        isUploadingAvatar = false,
                        userMessage = err.message ?: "Não foi possível carregar a foto de perfil."
                    )
                }
                return@launch
            }

            userRepository.updateUserProfile(
                userId = userId,
                displayName = currentUser.displayName.ifBlank { sessionManager.currentSession.displayName ?: "Chef CookTok" },
                username = currentUser.username.ifBlank { sessionManager.currentSession.username ?: userId },
                bio = currentUser.bio,
                preferredCategories = currentUser.preferredCategories,
                avatarUrl = uploadedUrl
            ).onSuccess { updated ->
                _uiState.update { state ->
                    state.copy(
                        isUploadingAvatar = false,
                        user = state.user.copy(avatarUrl = updated.avatarUrl),
                        userMessage = "Foto de perfil atualizada!"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isUploadingAvatar = false,
                        userMessage = err.message ?: "Erro ao guardar a foto de perfil no servidor."
                    )
                }
            }
        }
    }

    fun removeProfilePhoto() {
        val userId = sessionManager.currentSession.userId ?: return
        val currentUser = _uiState.value.user
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingAvatar = true) }
            userRepository.updateUserProfile(
                userId = userId,
                displayName = currentUser.displayName.ifBlank { sessionManager.currentSession.displayName ?: "Chef CookTok" },
                username = currentUser.username.ifBlank { sessionManager.currentSession.username ?: userId },
                bio = currentUser.bio,
                preferredCategories = currentUser.preferredCategories,
                avatarUrl = ""
            ).onSuccess {
                _uiState.update { state ->
                    state.copy(
                        isUploadingAvatar = false,
                        user = state.user.copy(avatarUrl = null),
                        userMessage = "Foto de perfil removida."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isUploadingAvatar = false,
                        userMessage = err.message ?: "Erro ao remover a foto de perfil."
                    )
                }
            }
        }
    }

    fun notifyMessage(message: String) {
        _uiState.update { it.copy(userMessage = message) }
    }

    // --- Listas de Favoritos Personalizadas (Persistidas no social-service + Room) ---
    fun selectFavoriteList(listId: String?) {
        _uiState.update { it.copy(selectedFavoriteListId = listId) }
    }

    fun createFavoriteList(listName: String) {
        val userId = sessionManager.currentSession.userId ?: return
        val trimmed = listName.trim()
        if (trimmed.isBlank() || trimmed.equals("Todas", ignoreCase = true)) {
            _uiState.update { it.copy(userMessage = "Escolhe um nome válido para a lista.") }
            return
        }
        viewModelScope.launch {
            socialRepository.createFavoriteList(userId, trimmed)
                .onSuccess { created ->
                    _uiState.update {
                        it.copy(
                            selectedFavoriteListId = created.id,
                            userMessage = "Lista \"$trimmed\" criada!"
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(userMessage = "Não foi possível criar a lista.") }
                }
        }
    }

    fun deleteFavoriteList(listId: String, listName: String) {
        viewModelScope.launch {
            socialRepository.deleteFavoriteList(listId)
            _uiState.update { state ->
                val nextSelected = if (state.selectedFavoriteListId == listId) null else state.selectedFavoriteListId
                state.copy(
                    selectedFavoriteListId = nextSelected,
                    userMessage = "Lista \"$listName\" removida."
                )
            }
        }
    }

    fun openListAssignmentDialog(recipe: Recipe) {
        _uiState.update { it.copy(recipeForListAssignment = recipe) }
    }

    fun closeListAssignmentDialog() {
        _uiState.update { it.copy(recipeForListAssignment = null) }
    }

    fun toggleRecipeInCustomList(recipeId: String, listId: String) {
        val userId = sessionManager.currentSession.userId ?: return
        val targetList = _uiState.value.customFavoriteLists.firstOrNull { it.id == listId } ?: return
        val alreadyIn = recipeId in targetList.recipeIds
        viewModelScope.launch {
            if (alreadyIn) {
                socialRepository.removeRecipeFromList(userId, listId, recipeId)
            } else {
                socialRepository.addRecipeToList(userId, listId, recipeId)
            }
        }
    }

    // --- Amigos ---
    fun openFriendProfile(friend: FriendProfile) {
        _uiState.update { it.copy(inspectedFriend = friend) }
    }

    fun closeFriendProfile() {
        _uiState.update { it.copy(inspectedFriend = null) }
    }

    // --- Partilha Direta e Mensagens ---
    fun startSharingRecipe(recipe: Recipe) {
        _uiState.update { it.copy(recipeToShare = recipe, friendToShareWith = null) }
    }

    fun startSharingWithFriend(friend: FriendProfile) {
        _uiState.update { it.copy(friendToShareWith = friend, recipeToShare = null) }
    }

    fun cancelSharing() {
        _uiState.update { it.copy(recipeToShare = null, friendToShareWith = null) }
    }

    fun confirmShareRecipeWithFriend(recipe: Recipe?, friend: FriendProfile, message: String) {
        val session = sessionManager.currentSession
        val userId = session.userId ?: return
        viewModelScope.launch {
            socialRepository.sendMessage(
                senderId = userId,
                senderName = session.displayName ?: "Chef CookTok",
                senderUsername = session.username ?: userId,
                recipientId = friend.id,
                recipeId = recipe?.id,
                recipeTitle = recipe?.title,
                text = message.trim().ifBlank {
                    if (recipe != null) "Partilhei esta receita contigo!" else ""
                }
            ).onSuccess { saved ->
                _uiState.update { state ->
                    state.copy(
                        recipeToShare = null,
                        friendToShareWith = null,
                        messages = listOf(saved) + state.messages,
                        userMessage = if (recipe != null) {
                            "Receita \"${recipe.title}\" partilhada com @${friend.username}!"
                        } else {
                            "Mensagem enviada para @${friend.username}!"
                        }
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        recipeToShare = null,
                        friendToShareWith = null,
                        userMessage = "Erro ao enviar (social-service indisponível)."
                    )
                }
            }
        }
    }

    fun logout() {
        sessionManager.enterGuestMode()
    }

    fun clearUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }
}
