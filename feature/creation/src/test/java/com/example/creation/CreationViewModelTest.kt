package com.example.creation

import android.content.SharedPreferences
import com.example.data.RecipeRepository
import com.example.data.SessionManager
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
class CreationViewModelTest {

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

    private class FakeRecipeRepository : RecipeRepository {
        val recipesFlow = MutableStateFlow<List<Recipe>>(emptyList())
        val createdRecipes = mutableListOf<Recipe>()

        override fun observeFeed(): Flow<List<Recipe>> = recipesFlow
        override fun observeFavorites(): Flow<List<Recipe>> = recipesFlow
        override fun searchLocalRecipes(query: String): Flow<List<Recipe>> = recipesFlow
        override suspend fun refreshFeed(filter: String, userId: String?): Result<Unit> = Result.success(Unit)
        override suspend fun fetchNewRecipesSince(since: Long): Result<List<Recipe>> = Result.success(emptyList())
        override suspend fun searchByInventory(
            query: String,
            ingredients: List<String>,
            maxDurationMinutes: Int?,
            difficulties: List<String>,
            categories: List<String>,
            sortBy: String
        ): Result<List<Recipe>> = Result.success(emptyList())
        override suspend fun uploadMedia(uriString: String, isVideo: Boolean, ownerId: String?): Result<String> =
            Result.success("http://10.0.2.2:8080/api/media/files/med_uploaded")
        override suspend fun createRecipe(recipe: Recipe): Result<Recipe> {
            createdRecipes += recipe
            return Result.success(recipe)
        }
        override suspend fun registerView(recipeId: String): Result<Int> = Result.success(1)
        override suspend fun toggleFavorite(recipeId: String) {}
        override suspend fun toggleLike(recipeId: String, userId: String?): Result<Unit> = Result.success(Unit)
    }

    @Test
    fun draftIngredient_formatsBrandDetailAndFractionPreviewCleanly() {
        val withBrand = DraftIngredient(
            name = "Natas",
            detail = "Mimosa",
            quantity = "200",
            unit = "ml"
        )
        assertEquals("Natas (Mimosa)", withBrand.formattedName())
        assertEquals("200 ml • Natas (Mimosa)", withBrand.formattedPreview())

        val fractionNoUnit = DraftIngredient(
            name = "Alho",
            detail = "",
            quantity = "1/2",
            unit = ""
        )
        assertEquals("Alho", fractionNoUnit.formattedName())
        assertEquals("1/2 • Alho", fractionNoUnit.formattedPreview())
    }

    @Test
    fun selectInventoryIngredient_populatesNameAndAddsCustomIngredientToCatalog() = runTest {
        val repo = FakeRecipeRepository()
        val session = SessionManager(FakePrefs())
        val vm = CreationViewModel(repo, session)

        val rowId = vm.uiState.value.ingredients.first().id
        vm.selectInventoryIngredient(rowId, "pimento fumado")

        val updated = vm.uiState.value
        assertEquals("Pimento fumado", updated.ingredients.first().name)
        assertTrue(updated.availableInventoryIngredients.contains("Pimento fumado"))
    }

    @Test
    fun postRecipe_withMissingMandatoryFields_populatesValidationErrors() = runTest {
        val repo = FakeRecipeRepository()
        val session = SessionManager(FakePrefs())
        session.setAuthenticatedUser(
            User(id = "user_1", username = "chef_bruno", displayName = "Chef Bruno"),
            "hdr.pld.sig"
        )
        val vm = CreationViewModel(repo, session)

        var published = false
        vm.postRecipe { published = true }

        assertFalse(published)
        assertTrue(vm.uiState.value.validationErrors.isNotEmpty())
        assertTrue(repo.createdRecipes.isEmpty())
    }

    @Test
    fun postRecipe_authenticatedValidForm_createsRecipeWithStructuredIngredients() = runTest {
        val repo = FakeRecipeRepository()
        val session = SessionManager(FakePrefs())
        session.setAuthenticatedUser(
            User(id = "user_1", username = "chef_bruno", displayName = "Chef Bruno"),
            "hdr.pld.sig"
        )
        val vm = CreationViewModel(repo, session)

        vm.onMediaSelected("content://media/photo_1", MediaType.PHOTO, MediaSource.GALLERY)
        vm.onTitleChange("Massa Cremosa de Alho")
        val rowId = vm.uiState.value.ingredients.first().id
        vm.updateIngredient(rowId, name = "Natas", detail = "Mimosa", quantity = "200", unit = "ml")
        vm.addIngredientRow()
        val secondId = vm.uiState.value.ingredients[1].id
        vm.updateIngredient(secondId, name = "Alho", quantity = "1/2", unit = "dentes")

        val stepId = vm.uiState.value.preparationSteps.first().id
        vm.updatePreparationStep(stepId, "Envolver a massa com o molho cremoso.")

        var publishedCount = 0
        vm.postRecipe { publishedCount++ }

        assertEquals(1, publishedCount)
        assertEquals(1, repo.createdRecipes.size)
        val saved = repo.createdRecipes.first()
        assertEquals("Natas (Mimosa)", saved.ingredients[0].name)
        assertEquals("200", saved.ingredients[0].quantity)
        assertEquals("ml", saved.ingredients[0].unit)
        assertEquals("1/2", saved.ingredients[1].quantity)
        assertEquals("dentes", saved.ingredients[1].unit)
    }
}
