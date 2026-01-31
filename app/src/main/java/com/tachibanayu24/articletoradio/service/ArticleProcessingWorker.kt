package com.tachibanayu24.articletoradio.service

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tachibanayu24.articletoradio.api.ArticleFetcher
import com.tachibanayu24.articletoradio.api.GeminiService
import com.tachibanayu24.articletoradio.api.VoicevoxService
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
        const val WORK_NAME = "article_processing"
    }

    override suspend fun doWork(): Result {
        Timber.d("ArticleProcessingWorker started")

        // Process pending articles
        while (true) {
            val article = articleRepository.getNextPendingArticle() ?: break

            // 記事ごとのキャラクター設定を使用
            val speakerName = VoicevoxService.getVoicevoxNameFromCharacterId(article.characterId)
            voicevoxService.setSpeaker(speakerName)

            Timber.d("Processing article: ${article.id} - ${article.url} (character: ${article.characterId})")

            try {
                // Step 1: Fetch article content
                articleRepository.updateStatus(article.id, ProcessingStatus.FETCHING_ARTICLE)
                Timber.d("Fetching article content...")
                val articleContent = articleFetcher.fetch(article.url)

                // Step 2: Generate script using Gemini
                articleRepository.updateStatus(article.id, ProcessingStatus.GENERATING_SCRIPT)
                Timber.d("Generating script with Gemini (character: $speakerName)...")
                val scriptResult = geminiService.generateScript(
                    articleContent = articleContent.content,
                    articleUrl = article.url,
                    detailLevel = article.detailLevel,
                    characterName = speakerName
                )

                Timber.d("Script generated - Cost: $${String.format("%.6f", scriptResult.estimatedCostUsd)}")

                // Step 3: Synthesize audio using VOICEVOX
                articleRepository.updateStatus(article.id, ProcessingStatus.SYNTHESIZING_AUDIO)
                Timber.d("Synthesizing audio with VOICEVOX (${scriptResult.segments.size} segments)...")

                val (audioData, emotionTimeline) = if (scriptResult.segments.isNotEmpty()) {
                    val result = voicevoxService.synthesizeSegmentsWithTimeline(scriptResult.segments)
                    result.audioData to result.timeline
                } else {
                    voicevoxService.synthesize(scriptResult.script) to emptyList()
                }

                // タイムラインをJSON文字列に変換
                val timelineJson = if (emotionTimeline.isNotEmpty()) {
                    emotionTimeline.joinToString(",", "[", "]") { segment ->
                        """{"emotion":"${segment.emotion.name}","startMs":${segment.startMs},"endMs":${segment.endMs}}"""
                    }
                } else null

                Timber.d("Timeline: $timelineJson")

                // Step 4: Save audio file
                val audioFile = File(context.filesDir, "audio_${article.id}.wav")
                audioFile.writeBytes(audioData)
                Timber.d("Audio saved: ${audioFile.absolutePath}")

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

                Timber.d("Article processed successfully: ${article.id}")

            } catch (e: Exception) {
                Timber.e(e, "Failed to process article: ${article.id}")
                articleRepository.updateStatus(
                    article.id,
                    ProcessingStatus.FAILED,
                    e.message
                )
            }
        }

        Timber.d("ArticleProcessingWorker completed")
        return Result.success()
    }
}
