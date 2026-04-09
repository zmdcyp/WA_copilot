package com.zanda.copilot.domain.repository

import com.zanda.copilot.data.local.TemplateEntity
import kotlinx.coroutines.flow.Flow

interface TemplateRepository {
    fun getAllActive(): Flow<List<TemplateEntity>>
    fun getByCategory(category: String): Flow<List<TemplateEntity>>
    suspend fun getById(id: String): TemplateEntity?
    fun getActiveCategories(): Flow<List<String>>
    suspend fun seedIfEmpty()
}
