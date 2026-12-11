package com.example.profile

import android.content.SharedPreferences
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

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

    private val recipes = listOf(
        Recipe(
            id = "rec_u1",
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
            difficulty = Difficulty.EASY,
            viewsCount = 150
        )
    )

    private class FakeRecipeRepo(items: List<Recipe>) : RecipeRepository {
        val flow = MutableStateFlow(items)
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
            Result.success(
                User(
                    id = userId,
                    username = if (userId == "user_1") "chef_bruno" else "novo_user",
                    displayName = if (userId == "user_1") "Chef Bruno" else "Novo User",
                    avatarUrl = "http://10.0.2.2:8080/api/media/files/avatar_$userId"
                )
            )
        override suspend fun getFriends(userId: String): Result<List<User>> =
            Result.success(
                if (userId == "user_1") listOf(User(id = "user_2", username = "maria_cook", displayName = "Maria"))
                else emptyList()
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

    private class FakeSocialRepo : SocialRepository {
        override fun observeFavoriteLists(userId: String): Flow<List<FavoriteList>> = MutableStateFlow(emptyList())
        override suspend fun refreshFavoriteLists(userId: String): Result<List<FavoriteList>> = Result.success(emptyList())
        override suspend fun createFavoriteList(userId: String, name: String): Result<FavoriteList> = Result.success(FavoriteList("l1", name))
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
        override suspend fun getMessages(userId: String, since: Long?): Result<List<DirectMessage>> = Result.success(emptyList())
        override suspend fun getCreatorStats(userId: String, fallbackRecipeIds: List<String>): Result<UserDashboardStats> =
            Result.success(
                UserDashboardStats(
                    totalViews = if (userId == "user_1") 150 else 0,
                    totalLikes = if (userId == "user_1") 12 else 0,
                    totalComments = 0,
                    averageRating = 0f,
                    ratingsHistogram = emptyMap(),
                    degraded = false
                )
            )
    }

    @Test
    fun refreshProfileBundle_loadsAvatarMutualFriendsAndResetsStatsOnAccountSwitch() = runTest {
        val session = SessionManager(FakePrefs())
        session.setAuthenticatedUser(
            User(id = "user_1", username = "chef_bruno", displayName = "Chef Bruno"),
            "hdr.pld.sig1"
        )

        val vm = ProfileViewModel(FakeRecipeRepo(recipes), FakeUserRepo(), FakeSocialRepo(), session)
        assertEquals(150, vm.uiState.value.stats.totalViews)
        assertEquals(1, vm.uiState.value.friends.size)
        assertEquals("http://10.0.2.2:8080/api/media/files/avatar_user_1", vm.uiState.value.user.avatarUrl)

        // Mudar para user_99 (sem receitas nem amigos) limpa imediatamente as estatísticas anteriores
        session.setAuthenticatedUser(
            User(id = "user_99", username = "novo_user", displayName = "Novo User"),
            "hdr.pld.sig99"
        )
        assertEquals(0, vm.uiState.value.stats.totalViews)
        assertEquals(0, vm.uiState.value.friends.size)
        assertEquals("novo_user", vm.uiState.value.user.username)
    }
}
