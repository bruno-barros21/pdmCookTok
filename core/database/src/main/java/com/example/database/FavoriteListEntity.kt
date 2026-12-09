package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.FavoriteList

@Entity(tableName = "favorite_lists")
data class FavoriteListEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val recipeIdsSerialized: String
)

fun FavoriteListEntity.toDomain(): FavoriteList = FavoriteList(
    id = id,
    name = name,
    recipeIds = if (recipeIdsSerialized.isBlank()) emptyList() else recipeIdsSerialized.split(",").filter { it.isNotBlank() }
)

fun FavoriteList.toEntity(userId: String): FavoriteListEntity = FavoriteListEntity(
    id = id,
    userId = userId,
    name = name,
    recipeIdsSerialized = recipeIds.joinToString(",")
)
