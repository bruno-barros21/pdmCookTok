package com.example.search

import android.content.SharedPreferences
import com.example.data.RecipeRepository
import com.example.data.SessionManager
import com.example.data.UserRepository
import com.example.model.Difficulty
import com.example.model.Ingredient
import com.example.model.Recipe
import com.example.model.User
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
class SearchViewModelTest {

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

    private val sampleRecipes = listOf(
        Recipe(
            id = "rec_1",
            title = "Frango com Arroz Cremoso",
            description = "Prato rápido",
            category = "Tradicional",
            authorId = "user_1",
            authorName = "Chef Bruno",
            authorUsername = "chef_bruno",
            videoUrl = null,
            photoUrl = null,
            ingredients = listOf(
                Ingredient("i1", "Frango", "300", "g"),
                Ingredient("i2", "Arroz", "200", "g"),
                Ingredient("i3", "Natas (Mimosa)", "100", "ml")
            ),
            steps = listOf("Passo 1"),
            durationMinutes = 20,
            portions = 2,
            difficulty = Difficulty.EASY
        ),
        Recipe(
            id = "rec_2",
            title = "Mousse de Chocolate",
            description = "Sobremesa intensa",
            category = "Sobremesas",
            authorId = "user_4",
            authorName = "Inês Costa",
            authorUsername = "ines_pastelaria",
            videoUrl = null,
            photoUrl = null,
            ingredients = listOf(Ingredient("i4", "Chocolate", "200", "g")),
            steps = listOf("Derreter chocolate"),
            durationMinutes = 25,
            portions = 4,
            difficulty = Difficulty.EASY
        )
    )

    private val sampleUsers = listOf(
        User(
            id = "user_2",
            username = "maria_cook",
            displayName = "Maria Silva",
            bio = "Especialista em estudantes universitários e massas frescas"
        ),
        User(
            id = "user_3",
            username = "chef_tiago",
            displayName = "Tiago Mendes",
            bio = "Grelhados tradicionais"
        )
    )

    private inner class FakeRecipeRepository : RecipeRepository {
        val flow = MutableStateFlow(sampleRecipes)
        var registeredViews = mutableListOf<String>()

        override fun observeFeed(): Flow<List<Recipe>> = flow
        override fun observeFavorites(): Flow<List<Recipe>> = flow
        override fun searchLocalRecipes(query: String): Flow<List<Recipe>> = flow
        override suspend fun refreshFeed(filter: String, userId: String?): Result<Unit> = Result.success(Unit)
        override suspend fun fetchNewRecipesSince(since: Long): Result<List<Recipe>> = Result.success(emptyList())
        override suspend fun searchByInventory(
            query: String,
            ingredients: List<String>,
            maxDurationMinutes: Int?,
            difficulties: List<String>,
            categories: List<String>,
            sortBy: String
        ): Result<List<Recipe>> {
            val q = query.lowercase()
            val filtered = sampleRecipes.filter { r ->
                val matchesQ = q.isBlank() || r.title.lowercase().contains(q)
                val matchesInv = ingredients.all { req ->
                    r.ingredients.any { it.name.contains(req, ignoreCase = true) }
                }
                val matchesCat = categories.isEmpty() || categories.any { it.equals(r.category, ignoreCase = true) }
                matchesQ && matchesInv && matchesCat
            }
            return Result.success(filtered)
        }
        override suspend fun uploadMedia(uriString: String, isVideo: Boolean, ownerId: String?): Result<String> =
            Result.success(uriString)
        override suspend fun createRecipe(recipe: Recipe): Result<Recipe> = Result.success(recipe)
        override suspend fun registerView(recipeId: String): Result<Int> {
            registeredViews += recipeId
            return Result.success(1)
        }
        override suspend fun toggleFavorite(recipeId: String) {}
        override suspend fun toggleLike(recipeId: String, userId: String?): Result<Unit> = Result.success(Unit)
    }

    private inner class FakeUserRepository : UserRepository {
        var searchCalls = 0
        override suspend fun searchUsers(query: String, requesterId: String?): Result<List<User>> {
            searchCalls++
            val q = query.lowercase()
            return Result.success(
                sampleUsers.filter {
                    it.displayName.lowercase().contains(q) || it.username.lowercase().contains(q)
                }
            )
        }
        override suspend fun login(username: String, password: String): Result<User> = throw UnsupportedOperationException()
        override suspend fun register(username: String, displayName: String, password: String, bio: String, preferredCategories: List<String>): Result<User> = throw UnsupportedOperationException()
        override suspend fun getUserProfile(userId: String, requesterId: String?): Result<User> = throw UnsupportedOperationException()
        override suspend fun updateUserProfile(userId: String, displayName: String, username: String, bio: String, avatarUrl: String?, preferredCategories: List<String>?): Result<User> = throw UnsupportedOperationException()
        override suspend fun uploadProfilePhoto(uriString: String, userId: String): Result<String> = throw UnsupportedOperationException()
        override suspend fun getFriends(userId: String): Result<List<User>> = Result.success(emptyList())
        override suspend fun getFollowing(userId: String): Result<List<User>> = Result.success(emptyList())
        override suspend fun followUser(followerId: String, targetUserId: String): Result<User> = throw UnsupportedOperationException()
        override suspend fun unfollowUser(followerId: String, targetUserId: String): Result<User> = throw UnsupportedOperationException()
    }

    @Test
    fun initialState_hasEmptyRecentsAndZeroResultsWithoutCriteria() = runTest {
        val recipeRepo = FakeRecipeRepository()
        val userRepo = FakeUserRepository()
        val vm = SearchViewModel(
            recipeRepository = recipeRepo,
            userRepository = userRepo,
            sessionManager = SessionManager(FakePrefs()),
            searchHistoryStore = SearchHistoryStore(FakePrefs())
        )

        val state = vm.uiState.value
        assertTrue(state.recentSearches.isEmpty())
        assertFalse(state.hasActiveRecipeCriteria)
        assertTrue(state.recipeResults.isEmpty())
        assertEquals(0, userRepo.searchCalls)
    }

    @Test
    fun recipeSearch_showsResultsOnlyWhenQueryInventoryOrFilterIsActive() = runTest {
        val vm = SearchViewModel(
            recipeRepository = FakeRecipeRepository(),
            userRepository = FakeUserRepository(),
            sessionManager = SessionManager(FakePrefs()),
            searchHistoryStore = SearchHistoryStore(FakePrefs())
        )

        // 1. Marcar "Natas" no inventário encontra "Frango com Arroz Cremoso" (que usa "Natas (Mimosa)")
        vm.toggleInventoryIngredient("Natas")
        assertTrue(vm.uiState.value.hasActiveRecipeCriteria)
        assertEquals(1, vm.uiState.value.recipeResults.size)
        assertEquals("rec_1", vm.uiState.value.recipeResults.first().recipe.id)

        // 2. Limpar inventário volta a esconder resultados
        vm.clearInventory()
        assertFalse(vm.uiState.value.hasActiveRecipeCriteria)
        assertTrue(vm.uiState.value.recipeResults.isEmpty())

        // 3. Aplicar filtro de categoria ativa os resultados
        vm.updateFilters(SearchFilters(selectedCategories = setOf("Sobremesas")))
        assertEquals(1, vm.uiState.value.recipeResults.size)
        assertEquals("rec_2", vm.uiState.value.recipeResults.first().recipe.id)
    }

    @Test
    fun userSearch_staysEmptyWhenQueryIsBlank_andMatchesOnlyNameOrUsernameNotBio() = runTest {
        val userRepo = FakeUserRepository()
        val vm = SearchViewModel(
            recipeRepository = FakeRecipeRepository(),
            userRepository = userRepo,
            sessionManager = SessionManager(FakePrefs()),
            searchHistoryStore = SearchHistoryStore(FakePrefs())
        )

        vm.selectSearchTarget(SearchTarget.USERS)
        assertFalse(vm.uiState.value.hasActiveUserQuery)
        assertTrue(vm.uiState.value.userResults.isEmpty())
        assertEquals(0, userRepo.searchCalls)

        // Palavra presente apenas na bio ("estudantes") NÃO devolve utilizadores
        vm.onQueryChanged("estudantes")
        assertTrue(vm.uiState.value.userResults.isEmpty())

        // Pesquisa por @username encontra maria_cook
        vm.onQueryChanged("@maria")
        assertEquals(1, vm.uiState.value.userResults.size)
        assertEquals("maria_cook", vm.uiState.value.userResults.first().username)
    }

    @Test
    fun recentSearches_persistAcrossViewModelRestarts_andCanBeCleared() = runTest {
        val historyPrefs = FakePrefs()
        val sessionPrefs = FakePrefs()

        val vm1 = SearchViewModel(
            recipeRepository = FakeRecipeRepository(),
            userRepository = FakeUserRepository(),
            sessionManager = SessionManager(sessionPrefs),
            searchHistoryStore = SearchHistoryStore(historyPrefs)
        )
        vm1.onQueryChanged("Frango")
        vm1.submitSearch()
        assertEquals(1, vm1.uiState.value.recentSearches.size)

        // Simula reinício da app com a mesma SharedPreferences
        val vm2 = SearchViewModel(
            recipeRepository = FakeRecipeRepository(),
            userRepository = FakeUserRepository(),
            sessionManager = SessionManager(sessionPrefs),
            searchHistoryStore = SearchHistoryStore(historyPrefs)
        )
        assertEquals(1, vm2.uiState.value.recentSearches.size)
        assertEquals("Frango", vm2.uiState.value.recentSearches.first().query)

        vm2.clearRecentSearches()
        assertTrue(SearchHistoryStore(historyPrefs).load().isEmpty())
    }
}
