package com.tachibanayu24.articletoradio.data.repository

import com.tachibanayu24.articletoradio.data.dao.ArticleDao
import com.tachibanayu24.articletoradio.data.entity.Article
import com.tachibanayu24.articletoradio.data.entity.DetailLevel
import com.tachibanayu24.articletoradio.data.entity.ProcessingStatus
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ArticleRepository @Inject constructor(
    private val articleDao: ArticleDao
) {
    fun getAllArticles(): Flow<List<Article>> = articleDao.getAllArticles()

    fun getArticleById(id: Long): Flow<Article?> = articleDao.getArticleByIdFlow(id)

    fun getPendingCount(): Flow<Int> = articleDao.getCountByStatuses(
        listOf(
            ProcessingStatus.PENDING,
            ProcessingStatus.FETCHING_ARTICLE,
            ProcessingStatus.GENERATING_SCRIPT,
            ProcessingStatus.SYNTHESIZING_AUDIO
        )
    )

    suspend fun createArticle(url: String, detailLevel: DetailLevel, characterId: String = "zundamon"): Long {
        val article = Article(
            url = url,
            detailLevel = detailLevel,
            characterId = characterId
        )
        return articleDao.insert(article)
    }

    suspend fun updateStatus(id: Long, status: ProcessingStatus, errorMessage: String? = null) {
        val article = articleDao.getArticleById(id) ?: return
        articleDao.update(
            article.copy(
                status = status,
                errorMessage = errorMessage,
                completedAt = if (status == ProcessingStatus.COMPLETED) System.currentTimeMillis() else null
            )
        )
    }

    suspend fun updateArticleResult(
        id: Long,
        title: String,
        summary: String,
        audioFilePath: String,
        publishedAt: String? = null,
        estimatedCostUsd: Double? = null,
        emotionTimeline: String? = null
    ) {
        val article = articleDao.getArticleById(id) ?: return
        articleDao.update(
            article.copy(
                title = title,
                summary = summary,
                audioFilePath = audioFilePath,
                publishedAt = publishedAt,
                estimatedCostUsd = estimatedCostUsd,
                emotionTimeline = emotionTimeline,
                status = ProcessingStatus.COMPLETED,
                completedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getNextPendingArticle(): Article? = articleDao.getNextPendingArticle()

    suspend fun getAllPendingArticles(): List<Article> = articleDao.getAllPendingArticles()

    suspend fun deleteArticle(id: Long) {
        articleDao.deleteById(id)
    }

    fun getCompletedArticles(): Flow<List<Article>> = articleDao.getCompletedArticles()

    suspend fun updatePlaybackPosition(id: Long, position: Long) {
        articleDao.updatePlaybackPosition(id, position)
    }

    suspend fun updatePlaybackState(id: Long, position: Long, duration: Long) {
        articleDao.updatePlaybackState(id, position, duration)
    }

    suspend fun markAsListened(id: Long) {
        articleDao.markAsListened(id)
    }
}
