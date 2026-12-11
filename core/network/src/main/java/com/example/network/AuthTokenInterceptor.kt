package com.example.network

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

interface AuthTokenProvider {
    fun currentToken(): String?
}

/**
 * Lê o token JWT diretamente das preferências privadas da sessão (partilhado com SessionManager
 * e disponível mesmo em processos de background do WorkManager).
 */
@Singleton
class SharedPrefsAuthTokenProvider @Inject constructor(
    @ApplicationContext context: Context
) : AuthTokenProvider {
    private val prefs = context.getSharedPreferences(SESSION_PREFS_NAME, Context.MODE_PRIVATE)

    override fun currentToken(): String? {
        val isGuest = prefs.getBoolean(KEY_IS_GUEST, true)
        if (isGuest) return null
        val raw = prefs.getString(KEY_TOKEN, null)?.trim()
        // Garante formato JWT (header.payload.signature)
        return raw?.takeIf { it.count { ch -> ch == '.' } == 2 }
    }

    companion object {
        const val SESSION_PREFS_NAME = "cooktok_session_prefs"
        private const val KEY_IS_GUEST = "is_guest"
        private const val KEY_TOKEN = "token"
    }
}

/**
 * Interceptor OkHttp que injeta automaticamente `Authorization: Bearer <jwt>`
 * em todos os pedidos autenticados enviados ao API Gateway.
 */
class AuthInterceptor(
    private val tokenProvider: AuthTokenProvider
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header("Authorization") != null) {
            return chain.proceed(original)
        }
        val token = tokenProvider.currentToken()
        val request = if (!token.isNullOrBlank()) {
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            original
        }
        return chain.proceed(request)
    }
}
