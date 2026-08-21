package com.example.data

import kotlinx.coroutines.flow.Flow

class HexPatternRepository(private val dao: HexPatternDao) {
    val allPatterns: Flow<List<HexPattern>> = dao.getAllPatterns()

    suspend fun savePattern(pattern: HexPattern): Long {
        return dao.insertPattern(pattern)
    }

    suspend fun deletePattern(id: Int) {
        dao.deletePatternById(id)
    }
}
