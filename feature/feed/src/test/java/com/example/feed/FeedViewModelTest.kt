package com.example.feed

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
import com.example.model.Ingredient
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
class FeedViewModelTest {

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

    private val brunoRecipe = Recipe(
        id = "rec_bruno",
        title = "Frango Cremoso",
        description = "Delicioso",
        category = "Tradicional",
        authorId = "user_1",
        authorName = "Chef Bruno",
        authorUsername = "chef_bruno",
        videoUrl = null,
        photoUrl = null,
        ingredients = listOf(Ingredient("i1", "Frango", "300", "g")),
        steps = listOf("Passo 1"),
        durationMinutes = 20,
        portions = 2,
        difficulty = Difficulty.EASY,
        viewsCount = 10
    )

    private class FakeRecipeRepository(initial: List<Recipe>) : RecipeRepository {
        val flow = MutableStateFlow(initial)
        val viewEvents = mutableListOf<String>()

        override fun observeFeed(): Flow<List<Recipe>> = flow
        override fun observeFavorites(): Flow<List<Recipe>> = flow
        override fun searchLocalRecipes(query: String): Flow<List<Recipe>> = flow
        override suspend fun refreshFeed(filter: String, userId: String?): Result<Unit> = Result.success(Unit)
        override suspend fun fetchNewRecipesSince(since: Long): Result<List<Recipe>> = Result.success(emptyList())
        override suspend fun searchByInventory(query: String, ingredients: List<String>, maxDurationMinutes: Int?, difficulties: List<String>, categories: List<String>, sortBy: String): Result<List<Recipe>> = Result.success(emptyList())
        override suspend fun uploadMedia(uriString: String, isVideo: Boolean, ownerId: String?): Result<String> = Result.success(uriString)
        override suspend fun createRecipe(recipe: Recipe): Result<Recipe> = Result.success(recipe)
        override suspend fun registerView(recipeId: String): Result<Int> {
            viewEvents += recipeId
            return Result.success(viewEvents.count { it == recipeId })
        }
        override suspend fun toggleFavorite(recipeId: String) {}
        override suspend fun toggleLike(recipeId: String, userId: String?): Result<Unit> = Result.success(Unit)
    }

    private class FakeUserRepository : UserRepository {
        val mutualFriends = listOf(User(id = "user_2", username = "maria_cook", displayName = "Maria Silva"))
        val allFollowing = listOf(
            User(id = "user_2", username = "maria_cook", displayName = "Maria Silva"),
            User(id = "user_3", username = "chef_tiago", displayName = "Tiago Mendes")
        )
        override suspend fun getFriends(userId: String): Result<List<User>> = Result.success(mutualFriends)
        override suspend fun getFollowing(userId: String): Result<List<User>> = Result.success(allFollowing)
        override suspend fun login(username: String, password: String): Result<User> = throw UnsupportedOperationException()
        override suspend fun register(username: String, displayName: String, password: String, bio: String, preferredCategories: List<String>): Result<User> = throw UnsupportedOperationException()
        override suspend fun searchUsers(query: String, requesterId: String?): Result<List<User>> = Result.success(emptyList())
        override suspend fun getUserProfile(userId: String, requesterId: String?): Result<User> = throw UnsupportedOperationException()
        override suspend fun updateUserProfile(userId: String, displayName: String, username: String, bio: String, avatarUrl: String?, preferredCategories: List<String>?): Result<User> = throw UnsupportedOperationException()
        override suspend fun uploadProfilePhoto(uriString: String, userId: String): Result<String> = throw UnsupportedOperationException()
        override suspend fun followUser(followerId: String, targetUserId: String): Result<User> = throw UnsupportedOperationException()
        override suspend fun unfollowUser(followerId: String, targetUserId: String): Result<User> = throw UnsupportedOperationException()
    }

    private class FakeSocialRepository : SocialRepository {
        val listsFlow = MutableStateFlow<List<FavoriteList>>(emptyList())
        override fun observeFavoriteLists(userId: String): Flow<List<FavoriteList>> = listsFlow
        override suspend fun refreshFavoriteLists(userId: String): Result<List<FavoriteList>> = Result.success(listsFlow.value)
        override suspend fun createFavoriteList(userId: String, name: String): Result<FavoriteList> {
            val created = FavoriteList(id = "list_new", name = name)
            listsFlow.value = listsFlow.value + created
            return Result.success(created)
        }
        override suspend fun addRecipeToList(userId: String, listId: String, recipeId: String): Result<Unit> {
            listsFlow.value = listsFlow.value.map {
                if (it.id == listId) it.copy(recipeIds = it.recipeIds + recipeId) else it
            }
            return Result.success(Unit)
        }
        override suspend fun removeRecipeFromList(userId: String, listId: String, recipeId: String): Result<Unit> = Result.success(Unit)
        override suspend fun deleteFavoriteList(listId: String): Result<Unit> = Result.success(Unit)
        override suspend fun toggleLike(recipeId: String, userId: String): Result<Pair<Boolean, Int>> = Result.success(true to 1)
        override suspend fun getUserLikedRecipeIds(userId: String): Result<Set<String>> = Result.success(emptySet())
        override suspend fun getComments(recipeId: String): Result<List<Comment>> = Result.success(emptyList())
        override suspend fun postComment(recipeId: String, authorId: String, authorName: String, authorUsername: String, text: String, rating: Int?): Result<Comment> = throw UnsupportedOperationException()
        override suspend fun rateRecipe(recipeId: String, userId: String, stars: Int): Result<RecipeRatingResult> = throw UnsupportedOperationException()
        override suspend fun getUserRatings(userId: String): Result<Map<String, Int>> = Result.success(emptyMap())
        override suspend fun sendMessage(senderId: String, senderName: String, senderUsername: String, recipientId: String, recipeId: String?, recipeTitle: String?, text: String): Result<DirectMessage> = throw UnsupportedOperationException()
        override suspend fun getMessages(userId: String, since: Long?): Result<List<DirectMessage>> = Result.success(emptyList())
        override suspend fun getCreatorStats(userId: String, fallbackRecipeIds: List<String>): Result<UserDashboardStats> = throw UnsupportedOperationException()
    }

    @Test
    fun onRecipeViewed_skipsAuthorSelfView_andCountsAgainWhenAnotherAccountLogsIn() = runTest {
        val recipeRepo = FakeRecipeRepository(listOf(brunoRecipe))
        val session = SessionManager(FakePrefs())
        // 1. Autor (user_1) autenticado vê a própria receita -> NÃO incrementa views
        session.setAuthenticatedUser(
            User(id = "user_1", username = "chef_bruno", displayName = "Chef Bruno"),
            "hdr.pld.sig1"
        )
        val vm = FeedViewModel(recipeRepo, FakeUserRepository(), FakeSocialRepository(), session)
        vm.onRecipeViewed("rec_bruno")
        assertTrue(recipeRepo.viewEvents.isEmpty())

        // 2. Outra conta (user_2) inicia sessão e vê a receita -> incrementa 1 vez
        session.setAuthenticatedUser(
            User(id = "user_2", username = "maria_cook", displayName = "Maria"),
            "hdr.pld.sig2"
        )
        vm.onRecipeViewed("rec_bruno")
        vm.onRecipeViewed("rec_bruno") // repetida na mesma sessão não duplica
        assertEquals(listOf("rec_bruno"), recipeRepo.viewEvents)

        // 3. Terceira conta (user_3) inicia sessão e vê a mesma receita -> incrementa novamente!
        session.setAuthenticatedUser(
            User(id = "user_3", username = "chef_tiago", displayName = "Tiago"),
            "hdr.pld.sig3"
        )
        vm.onRecipeViewed("rec_bruno")
        assertEquals(2, recipeRepo.viewEvents.size)
    }

    @Test
    fun mutualFriends_areSeparatedFromOneWayFollowing_andCreateListSavesRecipe() = runTest {
        val recipeRepo = FakeRecipeRepository(listOf(brunoRecipe))
        val socialRepo = FakeSocialRepository()
        val session = SessionManager(FakePrefs())
        session.setAuthenticatedUser(
            User(id = "user_1", username = "chef_bruno", displayName = "Chef Bruno"),
            "hdr.pld.sig1"
        )

        val vm = FeedViewModel(recipeRepo, FakeUserRepository(), socialRepo, session)
        val state = vm.uiState.value

        // Amigos contém apenas user_2 (mútuo), enquanto followedAuthorIds contém user_2 e user_3
        assertEquals(listOf("user_2"), state.friends.map { it.id })
        assertEquals(setOf("user_2", "user_3"), state.followedAuthorIds)

        // Criar lista personalizada no modal Guardar Receita associa imediatamente a receita
        vm.createListAndSaveRecipe("Jantares", "rec_bruno")
        assertEquals(1, vm.uiState.value.customFavoriteLists.size)
        assertTrue("rec_bruno" in vm.uiState.value.customFavoriteLists.first().recipeIds)
        assertTrue(vm.uiState.value.feedItems.first().isFavoriteByMe)
    }
}
