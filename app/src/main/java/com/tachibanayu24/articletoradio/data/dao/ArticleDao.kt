package com.tachibanayu24.articletoradio.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.tachibanayu24.articletoradio.data.entity.Article
import com.tachibanayu24.articletoradio.data.entity.ProcessingStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ArticleDao {
    @Query("SELECT * FROM articles ORDER BY createdAt DESC")
    fun getAllArticles(): Flow<List<Article>>

    @Query("SELECT * FROM articles WHERE status = :status ORDER BY createdAt ASC")
    fun getArticlesByStatus(status: ProcessingStatus): Flow<List<Article>>

    @Query("SELECT * FROM articles WHERE status = :status ORDER BY createdAt ASC LIMIT 1")
    suspend fun getNextPendingArticle(status: ProcessingStatus = ProcessingStatus.PENDING): Article?

    @Query("SELECT * FROM articles WHERE status = :status ORDER BY createdAt ASC")
    suspend fun getAllPendingArticles(status: ProcessingStatus = ProcessingStatus.PENDING): List<Article>

    @Query("SELECT * FROM articles WHERE id = :id")
    suspend fun getArticleById(id: Long): Article?

    @Query("SELECT * FROM articles WHERE id = :id")
    fun getArticleByIdFlow(id: Long): Flow<Article?>

    @Insert
    suspend fun insert(article: Article): Long

    @Update
    suspend fun update(article: Article)

    @Query("DELETE FROM articles WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM articles WHERE status IN (:statuses)")
    fun getCountByStatuses(statuses: List<ProcessingStatus>): Flow<Int>

    @Query("UPDATE articles SET playbackPosition = :position WHERE id = :id")
    suspend fun updatePlaybackPosition(id: Long, position: Long)

    @Query("UPDATE articles SET playbackPosition = :position, duration = :duration WHERE id = :id")
    suspend fun updatePlaybackState(id: Long, position: Long, duration: Long)

    @Query("UPDATE articles SET listenedAt = :listenedAt WHERE id = :id")
    suspend fun markAsListened(id: Long, listenedAt: Long = System.currentTimeMillis())

    @Query("UPDATE articles SET listenedAt = NULL WHERE id = :id")
    suspend fun markAsUnlistened(id: Long)

    @Query("SELECT * FROM articles WHERE status = :status ORDER BY createdAt DESC")
    fun getCompletedArticles(status: ProcessingStatus = ProcessingStatus.COMPLETED): Flow<List<Article>>
}
