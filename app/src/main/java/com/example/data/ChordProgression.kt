package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chord_progressions")
data class ChordProgression(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val rootKey: String,
    val mode: String,
    val tempoBpm: Int,
    val voice: String,
    val chordsData: String, // Format: Root_Type_Beats,Root_Type_Beats,...
    val createdAt: Long = System.currentTimeMillis()
)
