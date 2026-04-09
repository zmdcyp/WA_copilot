package com.zanda.copilot.data.repository

import com.zanda.copilot.data.local.SeedData
import com.zanda.copilot.data.local.TemplateDao
import com.zanda.copilot.data.local.TemplateEntity
import com.zanda.copilot.domain.repository.TemplateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TemplateRepositoryImpl @Inject constructor(
    private val templateDao: TemplateDao
) : TemplateRepository {

    override fun getAllActive(): Flow<List<TemplateEntity>> = templateDao.getAllActive()

    override fun getByCategory(category: String): Flow<List<TemplateEntity>> =
        templateDao.getByCategory(category)

    override suspend fun getById(id: String): TemplateEntity? = templateDao.getById(id)

    override fun getActiveCategories(): Flow<List<String>> = templateDao.getActiveCategories()

    override suspend fun seedIfEmpty() {
        val count = templateDao.getActiveCount().first()
        if (count == 0) {
            templateDao.upsertAll(SeedData.getTemplates())
        }
    }
}
