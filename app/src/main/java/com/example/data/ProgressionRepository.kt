package com.example.data

import kotlinx.coroutines.flow.Flow

class ProgressionRepository(private val progressionDao: ProgressionDao) {
    val allProgressions: Flow<List<ChordProgression>> = progressionDao.getAllProgressions()

    suspend fun insert(progression: ChordProgression): Long {
        return progressionDao.insertProgression(progression)
    }

    suspend fun deleteById(id: Int) {
        progressionDao.deleteProgressionById(id)
    }
}
