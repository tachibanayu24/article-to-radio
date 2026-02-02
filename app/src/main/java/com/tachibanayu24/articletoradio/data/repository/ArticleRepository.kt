package com.tachibanayu24.articletoradio.data.repository

import com.tachibanayu24.articletoradio.data.dao.ArticleDao
import com.tachibanayu24.articletoradio.data.entity.Article
import com.tachibanayu24.articletoradio.data.entity.DetailLevel
import com.tachibanayu24.articletoradio.data.entity.ProcessingStatus
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 記事データを管理するリポジトリ
 */
@Singleton
class ArticleRepository @Inject constructor(
    private val articleDao: ArticleDao
) {
    /**
     * 全記事を取得（作成日時の降順）
     */
    fun getAllArticles(): Flow<List<Article>> = articleDao.getAllArticles()

    /**
     * 指定IDの記事を取得（Flow）
     * @param id 記事ID
     */
    fun getArticleById(id: Long): Flow<Article?> = articleDao.getArticleByIdFlow(id)

    /**
     * 指定IDの記事を取得（一度だけ）
     * @param id 記事ID
     */
    suspend fun getArticleByIdOnce(id: Long): Article? = articleDao.getArticleById(id)

    /**
     * 処理待ちの記事数を取得
     */
    fun getPendingCount(): Flow<Int> = articleDao.getCountByStatuses(
        listOf(
            ProcessingStatus.PENDING,
            ProcessingStatus.FETCHING_ARTICLE,
            ProcessingStatus.GENERATING_SCRIPT,
            ProcessingStatus.SYNTHESIZING_AUDIO
        )
    )

    /**
     * 新しい記事を作成
     * @param url 記事のURL
     * @param detailLevel 解説の詳細度
     * @param characterId キャラクターID
     * @return 作成された記事のID
     */
    suspend fun createArticle(url: String, detailLevel: DetailLevel, characterId: String = "zundamon"): Long {
        val article = Article(
            url = url,
            detailLevel = detailLevel,
            characterId = characterId
        )
        return articleDao.insert(article)
    }

    /**
     * 記事の処理ステータスを更新
     * @param id 記事ID
     * @param status 新しいステータス
     * @param errorMessage エラーメッセージ（失敗時のみ）
     */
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

    /**
     * 記事の処理結果を更新
     * @param id 記事ID
     * @param title タイトル
     * @param summary 概要
     * @param audioFilePath 音声ファイルパス
     * @param publishedAt 公開日（任意）
     * @param estimatedCostUsd 推定コスト（任意）
     * @param emotionTimeline 感情タイムラインJSON（任意）
     */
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

    /**
     * 次の処理待ち記事を取得
     */
    suspend fun getNextPendingArticle(): Article? = articleDao.getNextPendingArticle()

    /**
     * 全ての処理待ち記事を取得
     */
    suspend fun getAllPendingArticles(): List<Article> = articleDao.getAllPendingArticles()

    /**
     * 記事を削除
     * @param id 記事ID
     */
    suspend fun deleteArticle(id: Long) {
        articleDao.deleteById(id)
    }

    /**
     * 完了した記事を取得
     */
    fun getCompletedArticles(): Flow<List<Article>> = articleDao.getCompletedArticles()

    /**
     * 再生位置を更新
     * @param id 記事ID
     * @param position 再生位置（ミリ秒）
     */
    suspend fun updatePlaybackPosition(id: Long, position: Long) {
        articleDao.updatePlaybackPosition(id, position)
    }

    /**
     * 再生状態を更新
     * @param id 記事ID
     * @param position 再生位置（ミリ秒）
     * @param duration 全体の長さ（ミリ秒）
     */
    suspend fun updatePlaybackState(id: Long, position: Long, duration: Long) {
        articleDao.updatePlaybackState(id, position, duration)
    }

    /**
     * 聴き終わりとしてマーク
     * @param id 記事ID
     */
    suspend fun markAsListened(id: Long) {
        articleDao.markAsListened(id)
    }

    /**
     * 未視聴としてマーク
     * @param id 記事ID
     */
    suspend fun markAsUnlistened(id: Long) {
        articleDao.markAsUnlistened(id)
    }

    /**
     * 視聴済み状態をトグル
     * @param id 記事ID
     * @param isCurrentlyListened 現在視聴済みかどうか
     */
    suspend fun toggleListened(id: Long, isCurrentlyListened: Boolean) {
        if (isCurrentlyListened) {
            articleDao.markAsUnlistened(id)
        } else {
            articleDao.markAsListened(id)
        }
    }
}
