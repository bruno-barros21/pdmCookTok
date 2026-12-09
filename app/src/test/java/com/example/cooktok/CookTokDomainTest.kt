package com.example.cooktok

import com.example.database.toDomain
import com.example.database.toEntity
import com.example.model.Difficulty
import com.example.model.Ingredient
import com.example.model.Recipe
import com.example.network.NetworkConfig
import com.example.network.UserDashboardStatsDto
import com.example.network.toDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CookTokDomainTest {

    @Test
    fun resolveMediaUrl_resolvesRelativeMediaServicePath() {
        val resolved = NetworkConfig.resolveMediaUrl("/api/media/files/med_123")
        assertEquals("http://10.0.2.2:8080/api/media/files/med_123", resolved)
    }

    @Test
    fun resolveMediaUrl_preservesAbsoluteUrls() {
        val url = "https://example.com/video.mp4"
        assertEquals(url, NetworkConfig.resolveMediaUrl(url))
    }

    @Test
    fun recipeEntityRoundTrip_preservesCategoryViewsAndCoordinates() {
        val recipe = Recipe(
            id = "rec_test",
            title = "Lasanha Caseira",
            description = "Receita de teste",
            category = "Massas",
            authorId = "user_1",
            authorName = "Chef Bruno",
            authorUsername = "chef_bruno",
            videoUrl = "http://10.0.2.2:8080/api/media/files/med_1",
            photoUrl = null,
            ingredients = listOf(Ingredient("i1", "Massa", "250", "g")),
            steps = listOf("Passo 1", "Passo 2"),
            durationMinutes = 40,
            portions = 4,
            difficulty = Difficulty.MEDIUM,
            locationName = "Porto, Portugal",
            latitude = 41.1579,
            longitude = -8.6291,
            viewsCount = 123,
            likesCount = 15,
            commentsCount = 4,
            averageRating = 4.6f,
            ratingsCount = 10
        )

        val roundTripped = recipe.toEntity().toDomain()
        assertEquals("Massas", roundTripped.category)
        assertEquals(123, roundTripped.viewsCount)
        assertEquals(41.1579, roundTripped.latitude!!, 0.0001)
        assertEquals("chef_bruno", roundTripped.authorUsername)
        assertEquals(1, roundTripped.ingredients.size)
        assertEquals(2, roundTripped.steps.size)
    }

    @Test
    fun dashboardStatsDto_mapsZeroToFiveHistogramAndDegradedFlag() {
        val dto = UserDashboardStatsDto(
            totalViews = 50,
            totalLikes = 10,
            totalComments = 3,
            averageRating = 3.5f,
            ratingsHistogram = mapOf("0" to 1, "5" to 3),
            degraded = true
        )
        val domain = dto.toDomain()
        assertTrue(domain.degraded)
        assertEquals(1, domain.ratingsHistogram[0])
        assertEquals(0, domain.ratingsHistogram[3])
        assertEquals(3, domain.ratingsHistogram[5])
    }
}
