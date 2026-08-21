package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HexPatternDao {
    @Query("SELECT * FROM hex_patterns ORDER BY createdAt DESC")
    fun getAllPatterns(): Flow<List<HexPattern>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPattern(pattern: HexPattern): Long

    @Query("DELETE FROM hex_patterns WHERE id = :id")
    suspend fun deletePatternById(id: Int)
}
