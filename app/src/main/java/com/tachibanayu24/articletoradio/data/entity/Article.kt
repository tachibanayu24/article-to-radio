package com.tachibanayu24.articletoradio.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "articles")
data class Article(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val url: String,
    val title: String? = null,
    val summary: String? = null,
    val detailLevel: DetailLevel,
    val status: ProcessingStatus = ProcessingStatus.PENDING,
    val audioFilePath: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

enum class DetailLevel {
    BRIEF,      // ざっくり
    MODERATE,   // ほどほど
    DETAILED    // くわしく
}

enum class ProcessingStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED
}
