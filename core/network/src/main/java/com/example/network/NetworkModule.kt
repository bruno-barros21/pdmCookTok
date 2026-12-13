package com.example.network

import android.os.Build
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

object NetworkConfig {
    private const val EMULATOR_BASE_URL = "http://10.0.2.2:8080/"
    private const val LAN_BASE_URL = "http://192.168.1.3:8080/"

    private fun isRunningOnEmulatorOrJvm(): Boolean {
        val fingerprint = runCatching { Build.FINGERPRINT }.getOrNull() ?: return true
        val model = runCatching { Build.MODEL }.getOrNull().orEmpty()
        val hardware = runCatching { Build.HARDWARE }.getOrNull().orEmpty()
        val product = runCatching { Build.PRODUCT }.getOrNull().orEmpty()
        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            model.contains("google_sdk", ignoreCase = true) ||
            model.contains("Emulator", ignoreCase = true) ||
            model.contains("Android SDK built for", ignoreCase = true) ||
            hardware.contains("goldfish", ignoreCase = true) ||
            hardware.contains("ranchu", ignoreCase = true) ||
            product.contains("sdk", ignoreCase = true)
    }

    val BASE_URL: String
        get() = if (isRunningOnEmulatorOrJvm()) EMULATOR_BASE_URL else LAN_BASE_URL

    fun resolveMediaUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val activeBase = BASE_URL.trimEnd('/')
        // Reescreve URLs do media-service gravados noutro host (ex.: emulador 10.0.2.2 vs telemóvel LAN)
        val mediaPathIdx = rawUrl.indexOf("/api/media/")
        if (mediaPathIdx >= 0 && (rawUrl.startsWith("http://10.0.2.2:") || rawUrl.startsWith("http://192.168.") || rawUrl.startsWith("http://localhost:"))) {
            return activeBase + rawUrl.substring(mediaPathIdx)
        }
        return when {
            rawUrl.startsWith("http://") ||
                rawUrl.startsWith("https://") ||
                rawUrl.startsWith("content://") ||
                rawUrl.startsWith("file://") -> rawUrl
            rawUrl.startsWith("/") -> activeBase + rawUrl
            else -> BASE_URL + rawUrl
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideAuthTokenProvider(
        impl: SharedPrefsAuthTokenProvider
    ): AuthTokenProvider = impl

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authTokenProvider: AuthTokenProvider
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(AuthInterceptor(authTokenProvider))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(NetworkConfig.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    @Provides
    @Singleton
    fun provideCookTokApi(retrofit: Retrofit): CookTokApi =
        retrofit.create(CookTokApi::class.java)
}
