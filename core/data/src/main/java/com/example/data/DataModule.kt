package com.example.data

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    @Singleton
    abstract fun bindRecipeRepository(
        impl: OfflineFirstRecipeRepository
    ): RecipeRepository

    @Binds
    @Singleton
    abstract fun bindUserRepository(
        impl: NetworkUserRepository
    ): UserRepository

    @Binds
    @Singleton
    abstract fun bindSocialRepository(
        impl: NetworkSocialRepository
    ): SocialRepository
}
