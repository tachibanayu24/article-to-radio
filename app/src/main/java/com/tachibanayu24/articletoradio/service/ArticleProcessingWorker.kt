package com.tachibanayu24.articletoradio.service

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tachibanayu24.articletoradio.api.ArticleFetcher
import com.tachibanayu24.articletoradio.api.GeminiService
import com.tachibanayu24.articletoradio.api.VoicevoxService
import com.tachibanayu24.articletoradio.data.entity.Article
import com.tachibanayu24.articletoradio.data.entity.ProcessingStatus
import com.tachibanayu24.articletoradio.data.repository.ArticleRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
        const val WORK_NAME = "article_processing"
        const val MAX_PARALLEL = 3
        private const val AUDIO_DIRECTORY = "audio"
    }

    override suspend fun doWork(): Result {
        Timber.d("ArticleProcessingWorker started")

        // ペンディング記事がなくなるまで繰り返し処理
        while (true) {
            val pendingArticles = articleRepository.getAllPendingArticles()
            if (pendingArticles.isEmpty()) {
                Timber.d("No more pending articles")
                break
            }

            Timber.d("Processing ${pendingArticles.size} articles in parallel (max $MAX_PARALLEL)")

            // MAX_PARALLEL件ずつ並列処理
            pendingArticles.chunked(MAX_PARALLEL).forEach { batch ->
                coroutineScope {
                    batch.map { article ->
                        async { processArticle(article) }
                    }.awaitAll()
                }
            }
        }

        Timber.d("ArticleProcessingWorker completed")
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

        } catch (e: Exception) {
            Timber.e(e, "[${article.id}] Failed to process article")
            articleRepository.updateStatus(
                article.id,
                ProcessingStatus.FAILED,
                e.message
            )
        }
    }
}
