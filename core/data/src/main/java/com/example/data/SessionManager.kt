package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.User
import com.example.model.UserSession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionManager(
    private val prefs: SharedPreferences
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    private val _session = MutableStateFlow(loadStoredSession())
    val session: StateFlow<UserSession> = _session.asStateFlow()

    val currentSession: UserSession
        get() = _session.value

    fun setAuthenticatedUser(user: User, token: String) {
        val updated = UserSession(
            isGuest = false,
            userId = user.id,
            username = user.username,
            displayName = user.displayName,
            avatarUrl = user.avatarUrl,
            token = token,
            preferredCategories = user.preferredCategories
        )
        persistSession(updated)
        _session.value = updated
    }

    fun updateUserProfile(user: User) {
        val current = _session.value
        if (current.isGuest || current.userId != user.id) return
        val updated = current.copy(
            username = user.username,
            displayName = user.displayName,
            avatarUrl = user.avatarUrl,
            preferredCategories = user.preferredCategories
        )
        persistSession(updated)
        _session.value = updated
    }

    fun enterGuestMode() {
        val guest = UserSession(isGuest = true)
        prefs.edit()
            .putBoolean(KEY_IS_GUEST, true)
            .remove(KEY_USER_ID)
            .remove(KEY_USERNAME)
            .remove(KEY_DISPLAY_NAME)
            .remove(KEY_AVATAR_URL)
            .remove(KEY_TOKEN)
            .remove(KEY_PREFERRED_CATEGORIES)
            .apply()
        _session.value = guest
    }

    fun getLastNotificationSyncAt(): Long =
        prefs.getLong(KEY_LAST_NOTIF_SYNC, System.currentTimeMillis() - 60_000L)

    fun setLastNotificationSyncAt(timestamp: Long) {
        prefs.edit().putLong(KEY_LAST_NOTIF_SYNC, timestamp).apply()
    }

    private fun loadStoredSession(): UserSession {
        val isGuest = prefs.getBoolean(KEY_IS_GUEST, true)
        val userId = prefs.getString(KEY_USER_ID, null)
        val token = prefs.getString(KEY_TOKEN, null)
        // Se não houver token ou for um token legado pré-JWT (sem 3 segmentos), limpa para modo visitante
        val hasValidJwtFormat = !token.isNullOrBlank() && token.count { it == '.' } == 2
        if (isGuest || userId.isNullOrBlank() || !hasValidJwtFormat) {
            return UserSession(isGuest = true)
        }
        val categoriesRaw = prefs.getString(KEY_PREFERRED_CATEGORIES, "").orEmpty()
        val categories = if (categoriesRaw.isBlank()) emptyList() else categoriesRaw.split("|").filter { it.isNotBlank() }
        return UserSession(
            isGuest = false,
            userId = userId,
            username = prefs.getString(KEY_USERNAME, null),
            displayName = prefs.getString(KEY_DISPLAY_NAME, null),
            avatarUrl = prefs.getString(KEY_AVATAR_URL, null),
            token = token,
            preferredCategories = categories
        )
    }

    private fun persistSession(session: UserSession) {
        prefs.edit()
            .putBoolean(KEY_IS_GUEST, session.isGuest)
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_USERNAME, session.username)
            .putString(KEY_DISPLAY_NAME, session.displayName)
            .putString(KEY_AVATAR_URL, session.avatarUrl)
            .putString(KEY_TOKEN, session.token)
            .putString(KEY_PREFERRED_CATEGORIES, session.preferredCategories.joinToString("|"))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "cooktok_session_prefs"
        private const val KEY_IS_GUEST = "is_guest"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USERNAME = "username"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_AVATAR_URL = "avatar_url"
        private const val KEY_TOKEN = "token"
        private const val KEY_PREFERRED_CATEGORIES = "preferred_categories"
        private const val KEY_LAST_NOTIF_SYNC = "last_notif_sync"
    }
}
