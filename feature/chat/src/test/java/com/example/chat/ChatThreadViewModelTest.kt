package com.example.chat

import android.content.SharedPreferences
import androidx.lifecycle.SavedStateHandle
import com.example.data.RecipeRatingResult
import com.example.data.RecipeRepository
import com.example.data.SessionManager
import com.example.data.SocialRepository
import com.example.data.UserRepository
import com.example.model.Comment
import com.example.model.Difficulty
import com.example.model.DirectMessage
import com.example.model.FavoriteList
import com.example.model.Recipe
import com.example.model.User
import com.example.model.UserDashboardStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatThreadViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakePrefs : SharedPreferences {
        private val map = mutableMapOf<String, Any?>()
        override fun getAll(): MutableMap<String, *> = map.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(k: String, v: String?) = apply { map[k] = v }
            override fun putStringSet(k: String, v: MutableSet<String>?) = apply { map[k] = v }
            override fun putInt(k: String, v: Int) = apply { map[k] = v }
            override fun putLong(k: String, v: Long) = apply { map[k] = v }
            override fun putFloat(k: String, v: Float) = apply { map[k] = v }
            override fun putBoolean(k: String, v: Boolean) = apply { map[k] = v }
            override fun remove(k: String) = apply { map.remove(k) }
            override fun clear() = apply { map.clear() }
            override fun commit(): Boolean = true
            override fun apply() {}
        }
    }

    private class FakeRecipeRepo : RecipeRepository {
        val sample = Recipe(
            id = "rec_1",
            title = "Frango Cremoso",
            description = "Teste",
            category = "Tradicional",
            authorId = "user_1",
            authorName = "Chef Bruno",
            authorUsername = "chef_bruno",
            videoUrl = null,
            photoUrl = null,
            ingredients = emptyList(),
            steps = emptyList(),
            durationMinutes = 20,
            portions = 2,
            difficulty = Difficulty.EASY
        )
        val flow = MutableStateFlow(listOf(sample))
        override fun observeFeed(): Flow<List<Recipe>> = flow
        override fun observeFavorites(): Flow<List<Recipe>> = flow
        override fun searchLocalRecipes(query: String): Flow<List<Recipe>> = flow
        override suspend fun refreshFeed(filter: String, userId: String?): Result<Unit> = Result.success(Unit)
        override suspend fun fetchNewRecipesSince(since: Long): Result<List<Recipe>> = Result.success(emptyList())
        override suspend fun searchByInventory(query: String, ingredients: List<String>, maxDurationMinutes: Int?, difficulties: List<String>, categories: List<String>, sortBy: String): Result<List<Recipe>> = Result.success(emptyList())
        override suspend fun uploadMedia(uriString: String, isVideo: Boolean, ownerId: String?): Result<String> = Result.success(uriString)
        override suspend fun createRecipe(recipe: Recipe): Result<Recipe> = Result.success(recipe)
        override suspend fun registerView(recipeId: String): Result<Int> = Result.success(1)
        override suspend fun toggleFavorite(recipeId: String) {}
        override suspend fun toggleLike(recipeId: String, userId: String?): Result<Unit> = Result.success(Unit)
    }

    private class FakeUserRepo : UserRepository {
        override suspend fun getUserProfile(userId: String, requesterId: String?): Result<User> =
            Result.success(User(id = userId, username = "maria_cook", displayName = "Maria Silva"))
        override suspend fun getFriends(userId: String): Result<List<User>> = Result.success(emptyList())
        override suspend fun getFollowing(userId: String): Result<List<User>> = Result.success(emptyList())
        override suspend fun login(username: String, password: String): Result<User> = throw UnsupportedOperationException()
        override suspend fun register(username: String, displayName: String, password: String, bio: String, preferredCategories: List<String>): Result<User> = throw UnsupportedOperationException()
        override suspend fun searchUsers(query: String, requesterId: String?): Result<List<User>> = Result.success(emptyList())
        override suspend fun updateUserProfile(userId: String, displayName: String, username: String, bio: String, avatarUrl: String?, preferredCategories: List<String>?): Result<User> = throw UnsupportedOperationException()
        override suspend fun uploadProfilePhoto(uriString: String, userId: String): Result<String> = Result.success(uriString)
        override suspend fun followUser(followerId: String, targetUserId: String): Result<User> = throw UnsupportedOperationException()
        override suspend fun unfollowUser(followerId: String, targetUserId: String): Result<User> = throw UnsupportedOperationException()
    }

    private class FakeSocialRepo : SocialRepository {
        val thread = mutableListOf(
            DirectMessage("m_in", "user_2", "Maria Silva", "maria_cook", "user_1", null, null, "Olá!", false, 1000L)
        )
        val markedReadPeers = mutableListOf<String>()

        override suspend fun getConversationMessages(peerId: String): Result<List<DirectMessage>> =
            Result.success(thread.toList())

        override suspend fun markConversationRead(peerId: String): Result<Unit> {
            markedReadPeers += peerId
            return Result.success(Unit)
        }

        override suspend fun sendMessage(
            senderId: String,
            senderName: String,
            senderUsername: String,
            recipientId: String,
            recipeId: String?,
            recipeTitle: String?,
            text: String
        ): Result<DirectMessage> {
            val saved = DirectMessage(
                id = "m_${thread.size + 1}",
                senderId = senderId,
                senderName = senderName,
                senderUsername = senderUsername,
                recipientId = recipientId,
                recipeId = recipeId,
                recipeTitle = recipeTitle,
                text = text,
                isRead = false,
                createdAt = 2000L + thread.size
            )
            thread += saved
            return Result.success(saved)
        }

        override suspend fun getMessages(userId: String, since: Long?): Result<List<DirectMessage>> = Result.success(thread)
        override fun observeFavoriteLists(userId: String): Flow<List<FavoriteList>> = MutableStateFlow(emptyList())
        override suspend fun refreshFavoriteLists(userId: String): Result<List<FavoriteList>> = Result.success(emptyList())
        override suspend fun createFavoriteList(userId: String, name: String): Result<FavoriteList> = throw UnsupportedOperationException()
        override suspend fun deleteFavoriteList(listId: String): Result<Unit> = Result.success(Unit)
        override suspend fun addRecipeToList(userId: String, listId: String, recipeId: String): Result<Unit> = Result.success(Unit)
        override suspend fun removeRecipeFromList(userId: String, listId: String, recipeId: String): Result<Unit> = Result.success(Unit)
        override suspend fun toggleLike(recipeId: String, userId: String): Result<Pair<Boolean, Int>> = Result.success(true to 1)
        override suspend fun getUserLikedRecipeIds(userId: String): Result<Set<String>> = Result.success(emptySet())
        override suspend fun getComments(recipeId: String): Result<List<Comment>> = Result.success(emptyList())
        override suspend fun postComment(recipeId: String, authorId: String, authorName: String, authorUsername: String, text: String, rating: Int?): Result<Comment> = throw UnsupportedOperationException()
        override suspend fun rateRecipe(recipeId: String, userId: String, stars: Int): Result<RecipeRatingResult> = throw UnsupportedOperationException()
        override suspend fun getUserRatings(userId: String): Result<Map<String, Int>> = Result.success(emptyMap())
        override suspend fun getCreatorStats(userId: String, fallbackRecipeIds: List<String>): Result<UserDashboardStats> = throw UnsupportedOperationException()
    }

    @Test
    fun threadViewModel_marksUnreadAsRead_andSendsTextAndRecipeMessages() = runTest {
        val socialRepo = FakeSocialRepo()
        val recipeRepo = FakeRecipeRepo()
        val session = SessionManager(FakePrefs())
        session.setAuthenticatedUser(
            User(id = "user_1", username = "chef_bruno", displayName = "Chef Bruno"),
            "hdr.pld.sig"
        )

        val vm = ChatThreadViewModel(
            savedStateHandle = SavedStateHandle(mapOf("friendId" to "user_2")),
            socialRepository = socialRepo,
            userRepository = FakeUserRepo(),
            recipeRepository = recipeRepo,
            sessionManager = session
        )

        // Marca automaticamente a mensagem recebida como lida
        assertEquals(listOf("user_2"), socialRepo.markedReadPeers)
        assertEquals("Maria Silva", vm.uiState.value.peerDisplayName)

        // Mensagem vazia não é enviada
        vm.onDraftChanged("   ")
        vm.sendMessage()
        assertEquals(1, vm.uiState.value.messages.size)

        // Enviar mensagem de texto limpa rascunho e acrescenta ao histórico
        vm.onDraftChanged("Tudo ótimo! Vou fazer hoje.")
        vm.sendMessage()
        assertEquals("", vm.uiState.value.draftText)
        assertEquals(2, vm.uiState.value.messages.size)
        assertEquals("Tudo ótimo! Vou fazer hoje.", vm.uiState.value.messages.last().text)

        // Enviar receita anexada
        vm.sendRecipe(recipeRepo.sample)
        assertEquals(3, vm.uiState.value.messages.size)
        assertEquals("rec_1", vm.uiState.value.messages.last().recipeId)
        assertTrue(vm.uiState.value.messages.last().recipeTitle == "Frango Cremoso")
    }
}
