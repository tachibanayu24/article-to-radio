package com.tachibanayu24.articletoradio.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tachibanayu24.articletoradio.ArticleToRadioApplication
import com.tachibanayu24.articletoradio.MainActivity
import com.tachibanayu24.articletoradio.R
import com.tachibanayu24.articletoradio.api.ArticleFetcher
import com.tachibanayu24.articletoradio.api.GeminiService
import com.tachibanayu24.articletoradio.api.VoicevoxService
import com.tachibanayu24.articletoradio.data.entity.Article
import com.tachibanayu24.articletoradio.data.entity.ProcessingStatus
import com.tachibanayu24.articletoradio.data.repository.ArticleRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber
import java.io.File

@HiltWorker
class ArticleProcessingWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val articleRepository: ArticleRepository,
    private val articleFetcher: ArticleFetcher,
    private val geminiService: GeminiService,
    private val voicevoxService: VoicevoxService
) : CoroutineWorker(context, workerParams) {

    companion object {
        const val KEY_ARTICLE_ID = "article_id"
        private const val AUDIO_DIRECTORY = "audio"
    }

    override suspend fun doWork(): Result {
        val articleId = inputData.getLong(KEY_ARTICLE_ID, -1L)
        if (articleId == -1L) {
            Timber.e("Article ID not provided")
            return Result.failure()
        }

        Timber.d("Processing article: $articleId")

        val article = articleRepository.getArticleByIdOnce(articleId)
        if (article == null) {
            Timber.e("Article not found: $articleId")
            return Result.failure()
        }

        if (article.status != ProcessingStatus.PENDING) {
            Timber.d("Article $articleId is not pending (status: ${article.status})")
            return Result.success()
        }

        processArticle(article)
        return Result.success()
    }

    private suspend fun processArticle(article: Article) {
        // 記事ごとのキャラクター設定を使用
        val speakerName = VoicevoxService.getVoicevoxNameFromCharacterId(article.characterId)

        Timber.d("Processing article: ${article.id} - ${article.url} (character: ${article.characterId})")

        try {
            // Step 1: Fetch article content
            articleRepository.updateStatus(article.id, ProcessingStatus.FETCHING_ARTICLE)
            Timber.d("[${article.id}] Fetching article content...")
            val articleContent = articleFetcher.fetch(article.url)

            // Step 2: Generate script using Gemini
            articleRepository.updateStatus(article.id, ProcessingStatus.GENERATING_SCRIPT)
            Timber.d("[${article.id}] Generating script with Gemini...")
            val scriptResult = geminiService.generateScript(
                articleContent = articleContent.content,
                articleUrl = article.url,
                detailLevel = article.detailLevel,
                characterName = speakerName
            )

            Timber.d("[${article.id}] Script generated - Cost: $${String.format("%.6f", scriptResult.estimatedCostUsd)}")

            // Step 3: Synthesize audio using VOICEVOX
            articleRepository.updateStatus(article.id, ProcessingStatus.SYNTHESIZING_AUDIO)
            Timber.d("[${article.id}] Synthesizing audio with VOICEVOX (${scriptResult.segments.size} segments)...")

            // 注入されたVoicevoxServiceを使用（スレッドセーフ・無状態）
            val (audioData, emotionTimeline) = if (scriptResult.segments.isNotEmpty()) {
                val result = voicevoxService.synthesizeSegmentsWithTimeline(
                    scriptResult.segments,
                    scriptResult.pronunciations,
                    speakerName
                )
                result.audioData to result.timeline
            } else {
                voicevoxService.synthesize(scriptResult.script, speakerName) to emptyList()
            }

            // タイムラインをJSON文字列に変換（台本テキストを含む）
            val timelineJson = if (emotionTimeline.isNotEmpty()) {
                emotionTimeline.joinToString(",", "[", "]") { segment ->
                    val escapedText = segment.text
                        .replace("\\", "\\\\")
                        .replace("\"", "\\\"")
                        .replace("\n", "\\n")
                    """{"text":"$escapedText","emotion":"${segment.emotion.name}","startMs":${segment.startMs},"endMs":${segment.endMs}}"""
                }
            } else null

            // Step 4: Save audio file
            val audioDir = File(context.filesDir, AUDIO_DIRECTORY).apply { mkdirs() }
            val audioFile = File(audioDir, "${article.id}.wav")
            audioFile.writeBytes(audioData)
            Timber.d("[${article.id}] Audio saved: ${audioFile.absolutePath}")

            // Step 5: Update article with results
            articleRepository.updateArticleResult(
                id = article.id,
                title = scriptResult.title,
                summary = scriptResult.summary,
                audioFilePath = audioFile.absolutePath,
                publishedAt = articleContent.publishedAt,
                estimatedCostUsd = scriptResult.estimatedCostUsd,
                emotionTimeline = timelineJson
            )

            Timber.d("[${article.id}] Article processed successfully")

            // 完了通知を発行
            showNotification(
                title = "変換完了",
                message = scriptResult.title,
                articleId = article.id
            )

        } catch (e: Exception) {
            Timber.e(e, "[${article.id}] Failed to process article")
            articleRepository.updateStatus(
                article.id,
                ProcessingStatus.FAILED,
                e.message
            )

            // 失敗通知を発行
            showNotification(
                title = "変換失敗",
                message = e.message ?: "エラーが発生しました",
                articleId = article.id
            )
        }
    }

    private fun showNotification(title: String, message: String, articleId: Long) {
        // 通知権限の確認
        if (ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Timber.d("Notification permission not granted")
            return
        }

        // タップ時にアプリを開くIntent
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            articleId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ArticleToRadioApplication.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(articleId.toInt(), notification)
    }
}
