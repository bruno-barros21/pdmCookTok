package com.example.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteListDao {

    @Query("SELECT * FROM favorite_lists WHERE userId = :userId ORDER BY name ASC")
    fun observeByUser(userId: String): Flow<List<FavoriteListEntity>>

    @Query("SELECT * FROM favorite_lists WHERE userId = :userId ORDER BY name ASC")
    suspend fun getByUserOnce(userId: String): List<FavoriteListEntity>

    @Upsert
    suspend fun upsertAll(lists: List<FavoriteListEntity>)

    @Upsert
    suspend fun upsert(list: FavoriteListEntity)

    @Query("DELETE FROM favorite_lists WHERE id = :listId")
    suspend fun deleteById(listId: String)

    @Query("DELETE FROM favorite_lists WHERE userId = :userId")
    suspend fun deleteByUser(userId: String)
}
