package com.tachibanayu24.articletoradio.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import timber.log.Timber
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class RssArticle(
    val title: String,
    val url: String,
    val source: String,
    val publishedAt: String
)

@Singleton
class GoogleNewsRssFetcher @Inject constructor() {

    companion object {
        private const val BASE_URL = "https://news.google.com/rss/search"

        private val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * キーワードで Google News RSS から記事を取得
     *
     * @param keywords 検索キーワードリスト（OR結合される）
     * @param maxResults 取得する最大記事数
     * @return RSSから取得した記事リスト
     */
    suspend fun fetchByKeywords(keywords: List<String>, maxResults: Int = 20): List<RssArticle> = withContext(Dispatchers.IO) {
        if (keywords.isEmpty()) {
            Timber.w("No keywords provided")
            return@withContext emptyList()
        }

        val query = keywords.joinToString(" OR ") { "\"$it\"" }
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val url = "$BASE_URL?q=$encodedQuery&hl=ja&gl=JP&ceid=JP:ja"

        Timber.d("Fetching Google News RSS: $url")

        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (compatible; ArticleToRadio/1.0)")
                .get()
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                Timber.e("RSS fetch failed: ${response.code}")
                return@withContext emptyList()
            }

            val xmlContent = response.body?.string() ?: return@withContext emptyList()
            parseRssFeed(xmlContent, maxResults)
        } catch (e: Exception) {
            Timber.e(e, "Failed to fetch Google News RSS")
            emptyList()
        }
    }

    /**
     * RSS XMLをパースして記事リストを生成
     */
    private fun parseRssFeed(xmlContent: String, maxResults: Int): List<RssArticle> {
        val articles = mutableListOf<RssArticle>()

        try {
            val doc = Jsoup.parse(xmlContent, "", org.jsoup.parser.Parser.xmlParser())
            val items = doc.select("item")

            Timber.d("Found ${items.size} items in RSS feed")

            for (item in items.take(maxResults)) {
                val title = item.selectFirst("title")?.text() ?: continue
                val googleUrl = item.selectFirst("link")?.text() ?: continue
                val source = item.selectFirst("source")?.text() ?: "Unknown"
                val pubDate = item.selectFirst("pubDate")?.text() ?: ""

                articles.add(
                    RssArticle(
                        title = title,
                        url = googleUrl,
                        source = source,
                        publishedAt = pubDate
                    )
                )
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to parse RSS feed")
        }

        Timber.d("Parsed ${articles.size} articles from RSS feed")
        return articles
    }

    /**
     * Google News URLを実際の記事URLにリダイレクト解決
     *
     * Google NewsのURLは https://news.google.com/rss/articles/... 形式で、
     * リダイレクトを追跡して実際の記事URLを取得する
     *
     * @param googleNewsUrl Google News RSSから取得したURL
     * @return 実際の記事URL
     */
    suspend fun resolveRedirect(googleNewsUrl: String): String = withContext(Dispatchers.IO) {
        try {
            // Google News URLからリダイレクト先を取得
            val noRedirectClient = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followRedirects(false)
                .build()

            val request = Request.Builder()
                .url(googleNewsUrl)
                .header("User-Agent", "Mozilla/5.0 (compatible; ArticleToRadio/1.0)")
                .get()
                .build()

            val response = noRedirectClient.newCall(request).execute()
            val redirectUrl = response.header("Location")

            if (redirectUrl != null && redirectUrl.startsWith("http")) {
                Timber.d("Resolved redirect: $googleNewsUrl -> $redirectUrl")
                redirectUrl
            } else {
                // リダイレクトがない場合、元のURLをそのまま返す
                Timber.w("No redirect found for $googleNewsUrl, using original")
                googleNewsUrl
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to resolve redirect for $googleNewsUrl")
            googleNewsUrl
        }
    }

    /**
     * 記事リストのURLをすべてリダイレクト解決
     *
     * @param articles 元の記事リスト
     * @return URLが解決された記事リスト
     */
    suspend fun resolveAllRedirects(articles: List<RssArticle>): List<RssArticle> {
        return articles.map { article ->
            val resolvedUrl = resolveRedirect(article.url)
            article.copy(url = resolvedUrl)
        }
    }
}
