package com.zanda.copilot.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TemplateDao {

    @Query("SELECT * FROM templates WHERE is_active = 1 ORDER BY category, sort_order")
    fun getAllActive(): Flow<List<TemplateEntity>>

    @Query("SELECT * FROM templates WHERE category = :category AND is_active = 1 ORDER BY sort_order")
    fun getByCategory(category: String): Flow<List<TemplateEntity>>

    @Query("SELECT * FROM templates WHERE id = :id")
    suspend fun getById(id: String): TemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(template: TemplateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(templates: List<TemplateEntity>)

    @Query("UPDATE templates SET is_active = 0 WHERE id = :id")
    suspend fun softDelete(id: String)

    @Query("SELECT DISTINCT category FROM templates WHERE is_active = 1 ORDER BY category")
    fun getActiveCategories(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM templates WHERE is_active = 1")
    fun getActiveCount(): Flow<Int>
}
