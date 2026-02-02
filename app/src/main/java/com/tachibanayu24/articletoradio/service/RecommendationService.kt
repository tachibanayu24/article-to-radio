package com.tachibanayu24.articletoradio.service

import com.tachibanayu24.articletoradio.api.GeminiFilterService
import com.tachibanayu24.articletoradio.api.GoogleNewsRssFetcher
import com.tachibanayu24.articletoradio.api.RssArticle
import com.tachibanayu24.articletoradio.data.entity.DetailLevel
import com.tachibanayu24.articletoradio.data.repository.ArticleRepository
import com.tachibanayu24.articletoradio.util.CharacterUtil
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
    private val geminiFilter: GeminiFilterService,
    private val articleRepository: ArticleRepository,
    private val processingScheduler: ProcessingScheduler
) {

    /**
     * 記事推薦を実行
     *
     * 1. Google News RSSから記事一覧を取得
     * 2. Geminiで関連性の高い記事を選定
     * 3. 選定された記事をDBに追加し、処理をスケジュール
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

        // 2. Geminiで記事を選定
        val filterResult = geminiFilter.filterArticles(
            articles = rssArticles,
            keywords = config.keywords,
            maxSelect = config.maxArticlesToCreate
        )

        if (filterResult.selectedArticles.isEmpty()) {
            Timber.w("No articles selected by Gemini")
            return RecommendationResult(0, 0, emptyList())
        }

        Timber.d("Gemini selected ${filterResult.selectedArticles.size} articles")

        // 3. 選定された記事のURLをリダイレクト解決
        val selectedRssArticles = filterResult.selectedArticles.mapNotNull { selected ->
            rssArticles.getOrNull(selected.index)?.let { article ->
                Pair(article, selected.reason)
            }
        }

        // 4. 各記事をDBに追加し、処理をスケジュール
        val addedArticles = mutableListOf<AddedArticle>()
        var failedCount = 0

        for ((rssArticle, reason) in selectedRssArticles) {
            try {
                // リダイレクト解決
                val resolvedUrl = rssFetcher.resolveRedirect(rssArticle.url)

                // キャラクター選択（null の場合はランダム）
                val characterId = config.characterId ?: selectRandomCharacter()

                // DBに記事を作成
                val articleId = articleRepository.createArticle(
                    url = resolvedUrl,
                    detailLevel = config.detailLevel,
                    characterId = characterId
                )

                // 処理をスケジュール
                processingScheduler.scheduleProcessing(articleId)

                addedArticles.add(
                    AddedArticle(
                        articleId = articleId,
                        title = rssArticle.title,
                        url = resolvedUrl,
                        reason = reason
                    )
                )

                Timber.d("Added article: ${rssArticle.title} (id=$articleId, character=$characterId)")
            } catch (e: Exception) {
                Timber.e(e, "Failed to add article: ${rssArticle.title}")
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
