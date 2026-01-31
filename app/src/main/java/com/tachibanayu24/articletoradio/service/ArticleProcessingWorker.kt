package com.tachibanayu24.articletoradio.service

import android.content.Context
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
import kotlinx.coroutines.flow.first
import timber.log.Timber
import java.io.File

private val Context.dataStore by preferencesDataStore(name = "settings")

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
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val VOICEVOX_URL = stringPreferencesKey("voicevox_url")
        val SELECTED_SPEAKER = stringPreferencesKey("selected_speaker")
    }

    override suspend fun doWork(): Result {
        Timber.d("ArticleProcessingWorker started")

        // Load settings
        val prefs = context.dataStore.data.first()
        val apiKey = prefs[GEMINI_API_KEY]
        val voicevoxUrl = prefs[VOICEVOX_URL] ?: "http://localhost:50021"
        val speaker = prefs[SELECTED_SPEAKER] ?: "ずんだもん"

        if (apiKey.isNullOrBlank()) {
            Timber.e("Gemini API key not configured")
            return Result.failure()
        }

        // Initialize services
        geminiService.initialize(apiKey)
        voicevoxService.configure(voicevoxUrl, speaker)

        // Process pending articles
        while (true) {
            val article = articleRepository.getNextPendingArticle() ?: break

            Timber.d("Processing article: ${article.id} - ${article.url}")

            try {
                // Update status to processing
                articleRepository.updateStatus(article.id, ProcessingStatus.PROCESSING)

                // Step 1: Fetch article content
                val articleContent = articleFetcher.fetch(article.url)

                // Step 2: Generate script using Gemini
                val scriptResult = geminiService.generateScript(
                    articleContent = articleContent.content,
                    articleUrl = article.url,
                    detailLevel = article.detailLevel
                )

                Timber.d("Script generated - Cost: $${String.format("%.6f", scriptResult.estimatedCostUsd)}")

                // Step 3: Synthesize audio using VOICEVOX
                val audioData = voicevoxService.synthesize(scriptResult.script)

                // Step 4: Save audio file
                val audioFile = File(context.filesDir, "audio_${article.id}.wav")
                audioFile.writeBytes(audioData)

                // Step 5: Update article with results
                articleRepository.updateArticleResult(
                    id = article.id,
                    title = scriptResult.title,
                    summary = scriptResult.summary,
                    audioFilePath = audioFile.absolutePath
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
