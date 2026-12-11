package com.example.data.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.RecipeRepository
import com.example.data.SessionManager
import com.example.data.SocialRepository
import com.example.data.UserRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SyncWorkerEntryPoint {
    fun recipeRepository(): RecipeRepository
    fun userRepository(): UserRepository
    fun socialRepository(): SocialRepository
    fun sessionManager(): SessionManager
}

class NewContentSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            SyncWorkerEntryPoint::class.java
        )
        val sessionManager = entryPoint.sessionManager()
        val recipeRepository = entryPoint.recipeRepository()
        val userRepository = entryPoint.userRepository()
        val socialRepository = entryPoint.socialRepository()

        val session = sessionManager.currentSession
        val since = sessionManager.getLastNotificationSyncAt()
        val now = System.currentTimeMillis()

        // 1. Verifica novas receitas publicadas (priorizando chefs seguidos)
        val followedIds = if (!session.isGuest && !session.userId.isNullOrBlank()) {
            userRepository.getFollowing(session.userId!!).getOrNull()?.map { it.id }?.toSet().orEmpty()
        } else {
            emptySet()
        }

        recipeRepository.fetchNewRecipesSince(since).onSuccess { newRecipes ->
            val relevant = newRecipes.filter { recipe ->
                recipe.authorId != session.userId &&
                    (followedIds.isEmpty() || recipe.authorId in followedIds)
            }
            relevant.take(3).forEach { recipe ->
                CookTokNotificationHelper.notifyNewRecipeFromFollowedChef(
                    context = applicationContext,
                    recipeId = recipe.id,
                    chefUsername = recipe.authorUsername.ifBlank { recipe.authorName },
                    recipeTitle = recipe.title
                )
            }
        }

        // 2. Verifica novas partilhas/mensagens recebidas por utilizadores registados
        if (!session.isGuest && !session.userId.isNullOrBlank()) {
            val userId = session.userId!!
            socialRepository.getMessages(userId = userId, since = since).onSuccess { msgs ->
                msgs.filter { it.recipientId == userId && it.senderId != userId }
                    .take(3)
                    .forEach { msg ->
                        CookTokNotificationHelper.notifySharedRecipeOrMessage(
                            context = applicationContext,
                            messageId = msg.id,
                            senderUsername = msg.senderUsername.ifBlank { msg.senderName },
                            recipeId = msg.recipeId,
                            recipeTitle = msg.recipeTitle,
                            text = msg.text
                        )
                    }
            }
        }

        sessionManager.setLastNotificationSyncAt(now)
        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "cooktok_new_content_sync"

        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<NewContentSyncWorker>(
                15,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
