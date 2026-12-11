package com.example.database

import com.example.model.Difficulty
import com.example.model.FavoriteList
import com.example.model.Ingredient
import com.example.model.Recipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseSerializationTest {

    @Test
    fun recipeEntity_jsonRoundTrip_preservesSpecialCharsFractionsAndBrands() {
        val original = Recipe(
            id = "rec_sec_1",
            title = "Molho Especial | Chef",
            description = "Teste com caracteres especiais ; || e frações",
            category = "Massas",
            authorId = "user_1",
            authorName = "Chef Bruno",
            authorUsername = "chef_bruno",
            videoUrl = null,
            photoUrl = "http://10.0.2.2:8080/api/media/files/med_1",
            ingredients = listOf(
                Ingredient("i1", "Natas (Mimosa | 35% gordura)", "200", "ml"),
                Ingredient("i2", "Alho; roxo", "1/2", "dentes")
            ),
            steps = listOf(
                "Misturar natas || mexer bem; reservar",
                "Juntar 1/2 dente de alho picado"
            ),
            durationMinutes = 15,
            portions = 2,
            difficulty = Difficulty.EASY,
            viewsCount = 42,
            likesCount = 7,
            commentsCount = 2,
            averageRating = 4.8f,
            ratingsCount = 5
        )

        val entity = original.toEntity()
        assertTrue(entity.ingredientsSerialized.startsWith("["))
        assertTrue(entity.stepsSerialized.startsWith("["))

        val restored = entity.toDomain()
        assertEquals(2, restored.ingredients.size)
        assertEquals("Natas (Mimosa | 35% gordura)", restored.ingredients[0].name)
        assertEquals("1/2", restored.ingredients[1].quantity)
        assertEquals("dentes", restored.ingredients[1].unit)
        assertEquals("Misturar natas || mexer bem; reservar", restored.steps[0])
    }

    @Test
    fun recipeEntity_legacyDelimiterFallback_readsOldCachedRowsCleanly() {
        val legacyEntity = RecipeEntity(
            id = "rec_legacy",
            title = "Arroz de Pato",
            description = "Linha antiga em cache Room",
            category = "Tradicional",
            authorId = "user_2",
            authorName = "Maria",
            authorUsername = "maria_cook",
            videoUrl = null,
            photoUrl = null,
            ingredientsSerialized = "i1|Arroz|300|g;i2|Pato|500|g",
            stepsSerialized = "Cozer o pato||Levar ao forno",
            durationMinutes = 60,
            portions = 4,
            difficulty = "MEDIUM",
            curiosities = null,
            locationName = null,
            latitude = null,
            longitude = null,
            viewsCount = 10,
            likesCount = 2,
            commentsCount = 0,
            averageRating = 4.0f,
            ratingsCount = 1,
            isLiked = false,
            isFavorite = true,
            createdAt = 1000L
        )

        val domain = legacyEntity.toDomain()
        assertEquals(2, domain.ingredients.size)
        assertEquals("Arroz", domain.ingredients[0].name)
        assertEquals("300", domain.ingredients[0].quantity)
        assertEquals("g", domain.ingredients[0].unit)
        assertEquals(listOf("Cozer o pato", "Levar ao forno"), domain.steps)
    }

    @Test
    fun favoriteListEntity_jsonAndLegacyCsvFallback_roundTripsCleanly() {
        val list = FavoriteList(
            id = "list_1",
            name = "Jantares Rápidos",
            recipeIds = listOf("rec_1", "rec_2")
        )
        val restoredJson = list.toEntity("user_1").toDomain()
        assertEquals(listOf("rec_1", "rec_2"), restoredJson.recipeIds)

        val legacyCsv = FavoriteListEntity(
            id = "list_legacy",
            userId = "user_1",
            name = "Antiga",
            recipeIdsSerialized = "rec_3,rec_4"
        ).toDomain()
        assertEquals(listOf("rec_3", "rec_4"), legacyCsv.recipeIds)
    }
}
