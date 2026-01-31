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
    val characterId: String = "zundamon", // キャラクターID
    val status: ProcessingStatus = ProcessingStatus.PENDING,
    val audioFilePath: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val publishedAt: String? = null,      // 記事の公開日
    val estimatedCostUsd: Double? = null, // Gemini API推定費用（USD）
    val emotionTimeline: String? = null,  // 感情タイムライン（JSON: [{emotion, startMs, endMs}]）
    // 視聴状態
    val playbackPosition: Long = 0,      // 再生位置（ミリ秒）
    val duration: Long = 0,               // 音声の長さ（ミリ秒）
    val listenedAt: Long? = null          // 聴き終わった日時（null = 未完了）
) {
    val playbackProgress: Float
        get() = if (duration > 0) (playbackPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f

    val isListened: Boolean
        get() = listenedAt != null

    val isPartiallyListened: Boolean
        get() = playbackPosition > 0 && listenedAt == null
}

enum class DetailLevel {
    BRIEF,      // ざっくり
    MODERATE,   // ほどほど
    DETAILED    // くわしく
}

enum class ProcessingStatus {
    PENDING,           // 待機中
    FETCHING_ARTICLE,  // 記事取得中
    GENERATING_SCRIPT, // 台本生成中
    SYNTHESIZING_AUDIO,// 音声合成中
    COMPLETED,         // 完了
    FAILED             // 失敗
}
