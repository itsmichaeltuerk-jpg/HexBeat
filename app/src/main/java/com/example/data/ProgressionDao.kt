package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressionDao {
    @Query("SELECT * FROM chord_progressions ORDER BY createdAt DESC")
    fun getAllProgressions(): Flow<List<ChordProgression>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgression(progression: ChordProgression): Long

    @Query("DELETE FROM chord_progressions WHERE id = :id")
    suspend fun deleteProgressionById(id: Int)
}
