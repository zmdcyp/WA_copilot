package com.zanda.copilot.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "templates")
data class TemplateEntity(
    @PrimaryKey val id: String,
    val category: String,
    val title: String,
    @ColumnInfo(name = "body_en") val bodyEn: String,
    @ColumnInfo(name = "body_ur") val bodyUr: String,
    val variables: String, // JSON array: ["customer_name","amount"]
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)
