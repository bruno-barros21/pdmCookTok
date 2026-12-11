package com.example.data

import android.content.SharedPreferences
import com.example.model.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeSharedPreferences : SharedPreferences {
    private val store = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = store.toMutableMap()
    override fun getString(key: String?, defValue: String?): String? = store[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (store[key] as? Set<String>)?.toMutableSet() ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = store[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = store[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = store[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = store[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = store.containsKey(key)
    override fun edit(): SharedPreferences.Editor = EditorImpl()
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    private inner class EditorImpl : SharedPreferences.Editor {
        private val staged = mutableMapOf<String, Any?>()
        private val removals = mutableSetOf<String>()
        private var clearAll = false

        override fun putString(key: String, value: String?): SharedPreferences.Editor = apply { staged[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor = apply { staged[key] = values }
        override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply { staged[key] = value }
        override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply { staged[key] = value }
        override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply { staged[key] = value }
        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply { staged[key] = value }
        override fun remove(key: String): SharedPreferences.Editor = apply { removals.add(key) }
        override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() {
            if (clearAll) store.clear()
            removals.forEach { store.remove(it) }
            staged.forEach { (k, v) ->
                if (v == null) store.remove(k) else store[k] = v
            }
        }
    }
}

class SessionManagerTest {

    @Test
    fun setAuthenticatedUser_persistsJwtSessionAndReloadsCleanly() {
        val prefs = FakeSharedPreferences()
        val manager = SessionManager(prefs)
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1c2VyXzEifQ.signature"
        val user = User(
            id = "user_1",
            username = "chef_bruno",
            displayName = "Chef Bruno",
            bio = "Cozinha portuguesa",
            avatarUrl = "http://10.0.2.2:8080/api/media/files/med_avatar",
            preferredCategories = listOf("Massas", "Tradicional")
        )

        manager.setAuthenticatedUser(user, jwt)

        val reloaded = SessionManager(prefs).currentSession
        assertFalse(reloaded.isGuest)
        assertEquals("user_1", reloaded.userId)
        assertEquals("chef_bruno", reloaded.username)
        assertEquals("http://10.0.2.2:8080/api/media/files/med_avatar", reloaded.avatarUrl)
        assertEquals(jwt, reloaded.token)
        assertEquals(listOf("Massas", "Tradicional"), reloaded.preferredCategories)
    }

    @Test
    fun loadStoredSession_rejectsLegacyUnsignedNonJwtTokenAndFallsBackToGuest() {
        val prefs = FakeSharedPreferences()
        prefs.edit()
            .putBoolean("is_guest", false)
            .putString("user_id", "user_1")
            .putString("username", "chef_bruno")
            .putString("token", "cooktok_user_1_unsigned_legacy_hex")
            .apply()

        val reloaded = SessionManager(prefs).currentSession
        assertTrue(reloaded.isGuest)
        assertNull(reloaded.token)
    }

    @Test
    fun enterGuestMode_wipesAllCredentialsAndToken() {
        val prefs = FakeSharedPreferences()
        val manager = SessionManager(prefs)
        manager.setAuthenticatedUser(
            User(id = "user_2", username = "maria_cook", displayName = "Maria"),
            "header.payload.signature"
        )

        manager.enterGuestMode()
        assertTrue(manager.currentSession.isGuest)
        assertNull(manager.currentSession.userId)
        assertNull(manager.currentSession.token)
    }
}
