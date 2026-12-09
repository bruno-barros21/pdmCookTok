package com.example.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [RecipeEntity::class, FavoriteListEntity::class],
    version = 2,
    exportSchema = false
)
abstract class CookTokDatabase : RoomDatabase() {
    abstract fun recipeDao(): RecipeDao
    abstract fun favoriteListDao(): FavoriteListDao
}
