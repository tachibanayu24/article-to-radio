package com.tachibanayu24.articletoradio.api

import android.util.Base64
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
                val googleNewsUrl = item.selectFirst("link")?.text() ?: continue
                val sourceElement = item.selectFirst("source")
                val source = sourceElement?.text() ?: "Unknown"
                val pubDate = item.selectFirst("pubDate")?.text() ?: ""

                Timber.d("Found article: $title -> $googleNewsUrl")

                articles.add(
                    RssArticle(
                        title = title,
                        url = googleNewsUrl,  // Google News URL（後でリダイレクト解決）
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
     * Google News URLを実際の記事URLに解決
     *
     * Google NewsのURLは https://news.google.com/rss/articles/CBMi... 形式で、
     * 記事IDにBase64エンコードされた実際のURLが含まれている
     *
     * @param googleNewsUrl Google News RSSから取得したURL
     * @return 実際の記事URL
     */
    suspend fun resolveRedirect(googleNewsUrl: String): String = withContext(Dispatchers.IO) {
        // Google News URL でない場合はそのまま返す
        if (!googleNewsUrl.contains("news.google.com")) {
            return@withContext googleNewsUrl
        }

        try {
            // 方法1: 記事IDからBase64デコードでURLを抽出
            val decodedUrl = decodeArticleId(googleNewsUrl)
            if (decodedUrl != null) {
                Timber.d("Resolved via Base64 decode: $googleNewsUrl -> $decodedUrl")
                return@withContext decodedUrl
            }

            // 方法2: HTTPリダイレクトを追跡
            val redirectUrl = followRedirects(googleNewsUrl)
            if (redirectUrl != null && redirectUrl != googleNewsUrl) {
                Timber.d("Resolved via redirect: $googleNewsUrl -> $redirectUrl")
                return@withContext redirectUrl
            }

            Timber.w("Could not resolve URL: $googleNewsUrl")
            googleNewsUrl
        } catch (e: Exception) {
            Timber.e(e, "Failed to resolve redirect for $googleNewsUrl")
            googleNewsUrl
        }
    }

    /**
     * Google News記事IDからURLをデコード
     */
    private fun decodeArticleId(googleNewsUrl: String): String? {
        try {
            // URLから記事IDを抽出 (articles/ の後、? の前)
            val articleIdMatch = Regex("""articles/([^?]+)""").find(googleNewsUrl)
            val articleId = articleIdMatch?.groupValues?.get(1) ?: return null

            Timber.d("Article ID: $articleId")

            // Base64デコード（URL-safe形式）
            val decoded = try {
                Base64.decode(articleId, Base64.URL_SAFE or Base64.NO_WRAP)
            } catch (e: Exception) {
                Timber.w("Base64 decode failed for $articleId")
                return null
            }

            // デコードされたバイト列からURLを抽出
            val decodedString = String(decoded, Charsets.UTF_8)
            Timber.d("Decoded string (first 200 chars): ${decodedString.take(200)}")

            // https:// または http:// で始まるURLを探す
            val urlMatch = Regex("""(https?://[^\s\u0000-\u001f]+)""").find(decodedString)
            val extractedUrl = urlMatch?.groupValues?.get(1)

            if (extractedUrl != null) {
                // URLの末尾にある制御文字や不正な文字を除去
                val cleanUrl = extractedUrl
                    .takeWhile { it.code >= 32 && it != '"' && it != '\'' && it != '>' && it != '<' }
                    .trimEnd { !it.isLetterOrDigit() && it !in "/-_.~:?&#=%+" }

                if (cleanUrl.length > 10 && !cleanUrl.contains("google.com")) {
                    Timber.d("Extracted URL: $cleanUrl")
                    return cleanUrl
                }
            }

            return null
        } catch (e: Exception) {
            Timber.e(e, "Failed to decode article ID")
            return null
        }
    }

    /**
     * HTTPリダイレクトを追跡してURLを解決
     */
    private fun followRedirects(googleNewsUrl: String): String? {
        try {
            // リダイレクトを自動追跡しないクライアントを使用
            val noRedirectClient = client.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()

            val request = Request.Builder()
                .url(googleNewsUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .get()
                .build()

            val response = noRedirectClient.newCall(request).execute()

            // 3xx リダイレクトレスポンスの場合、Location ヘッダーを取得
            if (response.code in 300..399) {
                val location = response.header("Location")
                if (location != null && !location.contains("news.google.com")) {
                    return location
                }
            }

            return null
        } catch (e: Exception) {
            Timber.w(e, "Failed to follow redirects")
            return null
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
