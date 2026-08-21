package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "hex_patterns")
data class HexPattern(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val kitName: String,
    val bpm: Int,
    val track0Hex: String,
    val track1Hex: String,
    val track2Hex: String,
    val track3Hex: String,
    val arrangement: String = "A,B,A,B",
    val createdAt: Long = System.currentTimeMillis()
)
