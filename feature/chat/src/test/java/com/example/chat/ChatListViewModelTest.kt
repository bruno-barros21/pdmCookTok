package com.example.chat

import android.content.SharedPreferences
import com.example.data.RecipeRatingResult
import com.example.data.SessionManager
import com.example.data.SocialRepository
import com.example.data.UserRepository
import com.example.model.Comment
import com.example.model.DirectMessage
import com.example.model.FavoriteList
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatListViewModelTest {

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

    private class FakeUserRepo : UserRepository {
        override suspend fun getFriends(userId: String): Result<List<User>> = Result.success(
            listOf(
                User(id = "user_2", username = "maria_cook", displayName = "Maria Silva", avatarUrl = "http://10.0.2.2:8080/api/media/files/m2")
            )
        )
        override suspend fun getUserProfile(userId: String, requesterId: String?): Result<User> = Result.success(
            User(id = userId, username = "chef_tiago", displayName = "Tiago Mendes")
        )
        override suspend fun getFollowing(userId: String): Result<List<User>> = Result.success(emptyList())
        override suspend fun login(username: String, password: String): Result<User> = throw UnsupportedOperationException()
        override suspend fun register(username: String, displayName: String, password: String, bio: String, preferredCategories: List<String>): Result<User> = throw UnsupportedOperationException()
        override suspend fun searchUsers(query: String, requesterId: String?): Result<List<User>> = Result.success(emptyList())
        override suspend fun updateUserProfile(userId: String, displayName: String, username: String, bio: String, avatarUrl: String?, preferredCategories: List<String>?): Result<User> = throw UnsupportedOperationException()
        override suspend fun uploadProfilePhoto(uriString: String, userId: String): Result<String> = Result.success(uriString)
        override suspend fun followUser(followerId: String, targetUserId: String): Result<User> = throw UnsupportedOperationException()
        override suspend fun unfollowUser(followerId: String, targetUserId: String): Result<User> = throw UnsupportedOperationException()
    }

    private class FakeSocialRepo(private val msgs: List<DirectMessage>) : SocialRepository {
        override suspend fun getMessages(userId: String, since: Long?): Result<List<DirectMessage>> = Result.success(msgs)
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
        override suspend fun sendMessage(senderId: String, senderName: String, senderUsername: String, recipientId: String, recipeId: String?, recipeTitle: String?, text: String): Result<DirectMessage> = throw UnsupportedOperationException()
        override suspend fun getCreatorStats(userId: String, fallbackRecipeIds: List<String>): Result<UserDashboardStats> = throw UnsupportedOperationException()
    }

    @Test
    fun refreshConversations_groupsByPeerSortsLatestAndCountsUnread() = runTest {
        val messages = listOf(
            DirectMessage("m1", "user_2", "Maria Silva", "maria_cook", "user_1", null, null, "Olá Bruno!", false, 1000L),
            DirectMessage("m2", "user_2", "Maria Silva", "maria_cook", "user_1", "rec_2", "Carbonara", "Vê esta receita", false, 3000L),
            DirectMessage("m3", "user_1", "Chef Bruno", "chef_bruno", "user_3", null, null, "Belo bacalhau!", true, 2000L)
        )
        val session = SessionManager(FakePrefs())
        session.setAuthenticatedUser(
            User(id = "user_1", username = "chef_bruno", displayName = "Chef Bruno"),
            "hdr.pld.sig"
        )

        val vm = ChatListViewModel(FakeSocialRepo(messages), FakeUserRepo(), session)
        val state = vm.uiState.value

        assertFalse(state.isGuest)
        assertEquals(2, state.conversations.size)
        // Maria (ts 3000) vem antes de Tiago (ts 2000)
        assertEquals("user_2", state.conversations[0].peerId)
        assertEquals(2, state.conversations[0].unreadCount)
        assertEquals("Carbonara", state.conversations[0].lastRecipeTitle)
        assertEquals("user_3", state.conversations[1].peerId)
        assertEquals(0, state.conversations[1].unreadCount)
        assertTrue(state.conversations[1].isLastMessageFromMe)
        // Amigos mútuos carregados para o modal "Nova Conversa"
        assertEquals(1, state.mutualFriends.size)
        assertEquals("maria_cook", state.mutualFriends.first().username)
    }
}
