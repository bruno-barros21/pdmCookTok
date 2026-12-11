package com.example.network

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
    const val BASE_URL = "http://10.0.2.2:8080/"

    fun resolveMediaUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        return when {
            rawUrl.startsWith("http://") || rawUrl.startsWith("https://") || rawUrl.startsWith("content://") -> rawUrl
            rawUrl.startsWith("/") -> BASE_URL.trimEnd('/') + rawUrl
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
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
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
