package com.tachibanayu24.articletoradio.service

import com.tachibanayu24.articletoradio.api.ArticleCandidate
import com.tachibanayu24.articletoradio.api.ArticleFetcher
import com.tachibanayu24.articletoradio.api.GeminiFilterService
import com.tachibanayu24.articletoradio.api.GoogleNewsRssFetcher
import com.tachibanayu24.articletoradio.data.entity.DetailLevel
import com.tachibanayu24.articletoradio.data.repository.ArticleRepository
import com.tachibanayu24.articletoradio.util.CharacterUtil
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

data class RecommendationConfig(
    val keywords: List<String> = listOf("スタートアップ", "ベンチャーキャピタル", "AI"),
    val maxRssResults: Int = 20,
    val maxArticlesToCreate: Int = 3,
    val detailLevel: DetailLevel = DetailLevel.DETAILED,
    val characterId: String? = null  // null = ランダム選択
)

data class RecommendationResult(
    val successCount: Int,
    val failedCount: Int,
    val addedArticles: List<AddedArticle>
)

data class AddedArticle(
    val articleId: Long,
    val title: String,
    val url: String,
    val reason: String
)

@Singleton
class RecommendationService @Inject constructor(
    private val rssFetcher: GoogleNewsRssFetcher,
    private val articleFetcher: ArticleFetcher,
    private val geminiFilter: GeminiFilterService,
    private val articleRepository: ArticleRepository,
    private val processingScheduler: ProcessingScheduler
) {

    /**
     * 記事推薦を実行
     *
     * 1. Google News RSSから記事一覧を取得
     * 2. Google News URLを実際の記事URLに解決
     * 3. 各記事のコンテンツをプレビュー取得して検証
     * 4. Geminiで関連性の高い記事を選定
     * 5. 選定された記事をDBに追加し、処理をスケジュール
     *
     * @param config 推薦設定
     * @return 推薦結果
     */
    suspend fun executeRecommendation(config: RecommendationConfig = RecommendationConfig()): RecommendationResult {
        Timber.d("Starting recommendation with keywords: ${config.keywords}")

        // 1. RSSから記事を取得
        val rssArticles = rssFetcher.fetchByKeywords(
            keywords = config.keywords,
            maxResults = config.maxRssResults
        )

        if (rssArticles.isEmpty()) {
            Timber.w("No articles found from RSS")
            return RecommendationResult(0, 0, emptyList())
        }

        Timber.d("Fetched ${rssArticles.size} articles from RSS")

        // 2. Google News URLを実際の記事URLに解決（並列実行）
        val resolvedArticles = coroutineScope {
            rssArticles.map { rssArticle ->
                async {
                    val resolvedUrl = rssFetcher.resolveRedirect(rssArticle.url)
                    rssArticle.copy(url = resolvedUrl)
                }
            }.awaitAll()
        }

        Timber.d("Resolved ${resolvedArticles.size} article URLs")

        // 3. 各記事のコンテンツをプレビュー取得（並列実行）
        val candidates = coroutineScope {
            resolvedArticles.map { rssArticle ->
                async {
                    val preview = articleFetcher.fetchPreview(rssArticle.url)
                    if (preview.isValid) {
                        ArticleCandidate(
                            rssArticle = rssArticle,
                            contentPreview = preview.contentPreview
                        )
                    } else {
                        Timber.d("Skipping invalid article: ${rssArticle.title} (${preview.contentLength} chars)")
                        null
                    }
                }
            }.awaitAll().filterNotNull()
        }

        if (candidates.isEmpty()) {
            Timber.w("No valid articles after content validation")
            return RecommendationResult(0, 0, emptyList())
        }

        Timber.d("${candidates.size}/${rssArticles.size} articles passed content validation")

        // 4. Geminiで記事を選定
        val filterResult = geminiFilter.filterArticles(
            candidates = candidates,
            keywords = config.keywords,
            maxSelect = config.maxArticlesToCreate
        )

        if (filterResult.selectedArticles.isEmpty()) {
            Timber.w("No articles selected by Gemini")
            return RecommendationResult(0, 0, emptyList())
        }

        Timber.d("Gemini selected ${filterResult.selectedArticles.size} articles")

        // 5. 選定された記事を取得
        val selectedCandidates = filterResult.selectedArticles.mapNotNull { selected ->
            candidates.getOrNull(selected.index)?.let { candidate ->
                Pair(candidate, selected.reason)
            }
        }

        // 6. 各記事をDBに追加し、処理をスケジュール
        val addedArticles = mutableListOf<AddedArticle>()
        var failedCount = 0

        for ((candidate, reason) in selectedCandidates) {
            try {
                val articleUrl = candidate.rssArticle.url

                // キャラクター選択（null の場合はランダム）
                val characterId = config.characterId ?: selectRandomCharacter()

                // DBに記事を作成
                val articleId = articleRepository.createArticle(
                    url = articleUrl,
                    detailLevel = config.detailLevel,
                    characterId = characterId
                )

                // 処理をスケジュール
                processingScheduler.scheduleProcessing(articleId)

                addedArticles.add(
                    AddedArticle(
                        articleId = articleId,
                        title = candidate.rssArticle.title,
                        url = articleUrl,
                        reason = reason
                    )
                )

                Timber.d("Added article: ${candidate.rssArticle.title} (id=$articleId, url=$articleUrl, character=$characterId)")
            } catch (e: Exception) {
                Timber.e(e, "Failed to add article: ${candidate.rssArticle.title}")
                failedCount++
            }
        }

        val result = RecommendationResult(
            successCount = addedArticles.size,
            failedCount = failedCount,
            addedArticles = addedArticles
        )

        Timber.d("Recommendation completed: ${result.successCount} success, ${result.failedCount} failed")
        return result
    }

    /**
     * 利用可能なキャラクターからランダムに選択
     */
    private fun selectRandomCharacter(): String {
        val characterIds = CharacterUtil.getCharacterIds()
        return characterIds[Random.nextInt(characterIds.size)]
    }
}
