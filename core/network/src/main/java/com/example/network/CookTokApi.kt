package com.example.network

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface CookTokApi {

    // ==================== USER SERVICE ====================
    @POST("api/users/register")
    suspend fun register(@Body request: AuthRequestDto): AuthResponseDto

    @POST("api/users/login")
    suspend fun login(@Body request: AuthRequestDto): AuthResponseDto

    @GET("api/users")
    suspend fun searchUsers(
        @Query("q") query: String = "",
        @Query("requesterId") requesterId: String? = null
    ): List<UserDto>

    @GET("api/users/{id}")
    suspend fun fetchUserProfile(
        @Path("id") userId: String,
        @Query("requesterId") requesterId: String? = null
    ): UserDto

    @PUT("api/users/{id}")
    suspend fun updateUserProfile(
        @Path("id") userId: String,
        @Body request: UpdateUserProfileRequestDto
    ): UserDto

    @GET("api/users/{id}/friends")
    suspend fun fetchUserFriends(
        @Path("id") userId: String
    ): List<UserDto>

    @GET("api/users/{id}/following")
    suspend fun fetchUserFollowing(
        @Path("id") userId: String
    ): List<UserDto>

    @POST("api/users/{id}/follow")
    suspend fun followUser(
        @Path("id") followerId: String,
        @Body request: FollowRequestDto
    ): UserDto

    @DELETE("api/users/{id}/follow/{targetId}")
    suspend fun unfollowUser(
        @Path("id") followerId: String,
        @Path("targetId") targetUserId: String
    ): UserDto

    // ==================== RECIPE SERVICE ====================
    @GET("api/recipes/feed")
    suspend fun fetchFeed(
        @Query("filter") filter: String = "recent",
        @Query("category") category: String? = null,
        @Query("authorId") authorId: String? = null,
        @Query("since") since: Long? = null
    ): List<RecipeDto>

    @POST("api/recipes")
    suspend fun createRecipe(
        @Body recipe: RecipeDto
    ): RecipeDto

    @POST("api/recipes/search")
    suspend fun searchByInventory(
        @Body request: InventorySearchRequestDto
    ): List<RecipeDto>

    @POST("api/recipes/{id}/view")
    suspend fun registerRecipeView(
        @Path("id") recipeId: String
    ): RecipeDto

    // ==================== SOCIAL SERVICE ====================
    @POST("api/social/recipes/{id}/like")
    suspend fun toggleLike(
        @Path("id") recipeId: String,
        @Body request: LikeRequestDto
    ): LikeResponseDto

    @GET("api/social/users/{userId}/likes")
    suspend fun fetchUserLikes(
        @Path("userId") userId: String
    ): List<String>

    @GET("api/social/recipes/{id}/comments")
    suspend fun fetchComments(
        @Path("id") recipeId: String
    ): List<CommentDto>

    @POST("api/social/recipes/{id}/comments")
    suspend fun postComment(
        @Path("id") recipeId: String,
        @Body comment: CommentDto
    ): CommentDto

    @POST("api/social/recipes/{id}/rating")
    suspend fun rateRecipe(
        @Path("id") recipeId: String,
        @Body request: RatingRequestDto
    ): RatingResponseDto

    @GET("api/social/users/{userId}/ratings")
    suspend fun fetchUserRatings(
        @Path("userId") userId: String
    ): Map<String, Int>

    @GET("api/social/users/{userId}/lists")
    suspend fun fetchFavoriteLists(
        @Path("userId") userId: String
    ): List<FavoriteListDto>

    @POST("api/social/users/{userId}/lists")
    suspend fun createFavoriteList(
        @Path("userId") userId: String,
        @Body request: CreateFavoriteListRequestDto
    ): FavoriteListDto

    @DELETE("api/social/lists/{listId}")
    suspend fun deleteFavoriteList(
        @Path("listId") listId: String
    )

    @POST("api/social/lists/{listId}/recipes")
    suspend fun addRecipeToList(
        @Path("listId") listId: String,
        @Body request: AddRecipeToListRequestDto
    )

    @DELETE("api/social/lists/{listId}/recipes/{recipeId}")
    suspend fun removeRecipeFromList(
        @Path("listId") listId: String,
        @Path("recipeId") recipeId: String
    )

    @POST("api/social/messages")
    suspend fun sendDirectMessage(
        @Body message: DirectMessageDto
    ): DirectMessageDto

    @GET("api/social/users/{userId}/messages")
    suspend fun fetchDirectMessages(
        @Path("userId") userId: String,
        @Query("since") since: Long? = null
    ): List<DirectMessageDto>

    @GET("api/social/conversations/{peerId}/messages")
    suspend fun fetchConversationMessages(
        @Path("peerId") peerId: String
    ): List<DirectMessageDto>

    @PATCH("api/social/conversations/{peerId}/read")
    suspend fun markConversationRead(
        @Path("peerId") peerId: String
    )

    @GET("api/social/users/{userId}/stats")
    suspend fun fetchUserStats(
        @Path("userId") userId: String,
        @Query("recipeIds") recipeIds: String? = null
    ): UserDashboardStatsDto

    // ==================== MEDIA SERVICE ====================
    @Multipart
    @POST("api/media/upload")
    suspend fun uploadMedia(
        @Part file: MultipartBody.Part,
        @Part("ownerId") ownerId: RequestBody? = null
    ): MediaUploadResponseDto
}
