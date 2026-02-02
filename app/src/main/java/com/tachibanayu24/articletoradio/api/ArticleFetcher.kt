package com.tachibanayu24.articletoradio.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class ArticleContent(
    val title: String,
    val content: String,
    val url: String,
    val publishedAt: String? = null  // ISO 8601 or human-readable date
)

data class ArticlePreview(
    val url: String,
    val title: String,
    val contentPreview: String,  // 先頭500文字程度
    val contentLength: Int,
    val isValid: Boolean  // 十分なコンテンツがあるか
)

/**
 * Web記事のコンテンツを取得するサービス
 */
@Singleton
class ArticleFetcher @Inject constructor() {

    companion object {
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        private const val TIMEOUT_MS = 30000L
        private const val MAX_CONTENT_LENGTH = 50000
        private const val PREVIEW_LENGTH = 300
        private const val MIN_VALID_CONTENT_LENGTH = 300  // 最低300文字以上を有効とみなす

        private val client = OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /**
     * 記事のプレビューを取得（コンテンツ検証用）
     *
     * @param url 記事のURL
     * @return 記事プレビュー（本文が十分かどうかの判定含む）
     */
    suspend fun fetchPreview(url: String): ArticlePreview = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                Timber.w("Preview fetch failed for $url: HTTP ${response.code}")
                return@withContext ArticlePreview(
                    url = url,
                    title = "",
                    contentPreview = "",
                    contentLength = 0,
                    isValid = false
                )
            }

            val html = response.body?.string() ?: ""
            val doc = Jsoup.parse(html, url)

            val title = extractTitle(doc)
            val content = extractContent(doc)
            val preview = content.take(PREVIEW_LENGTH)
            val isValid = content.length >= MIN_VALID_CONTENT_LENGTH

            Timber.d("Preview: $title (${content.length} chars, valid=$isValid)")

            ArticlePreview(
                url = url,
                title = title,
                contentPreview = preview,
                contentLength = content.length,
                isValid = isValid
            )
        } catch (e: Exception) {
            Timber.w(e, "Failed to fetch preview for $url")
            ArticlePreview(
                url = url,
                title = "",
                contentPreview = "",
                contentLength = 0,
                isValid = false
            )
        }
    }

    /**
     * 指定URLから記事コンテンツを取得する
     *
     * @param url 記事のURL
     * @return 記事コンテンツ（タイトル、本文、公開日など）
     * @throws Exception 取得に失敗した場合
     */
    suspend fun fetch(url: String): ArticleContent = withContext(Dispatchers.IO) {
        try {
            // OkHttpでHTMLを取得
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                throw Exception("HTTP ${response.code}")
            }

            val html = response.body?.string()
                ?: throw Exception("Empty response body")

            // JsoupでHTMLをパース
            val doc = Jsoup.parse(html, url)

            val title = extractTitle(doc)
            val content = extractContent(doc)
            val publishedAt = extractPublishedDate(doc)

            Timber.d("Fetched article: $title (${content.length} chars), published: $publishedAt")

            ArticleContent(
                title = title,
                content = content,
                url = url,
                publishedAt = publishedAt
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to fetch article: $url")
            throw Exception(toUserFriendlyMessage(e), e)
        }
    }

    /**
     * 技術的なエラーメッセージをユーザー向けに変換
     */
    private fun toUserFriendlyMessage(e: Exception): String {
        val message = e.message ?: ""
        return when {
            message.contains("Unable to resolve host") ||
            message.contains("No address associated with hostname") ||
            message.contains("UnknownHostException") ->
                "ネットワーク接続を確認してください"

            message.contains("timeout", ignoreCase = true) ||
            message.contains("SocketTimeoutException") ->
                "接続がタイムアウトしました。時間をおいて再試行してください"

            message.contains("Connection refused") ->
                "サーバーに接続できませんでした"

            message.contains("SSL") || message.contains("Certificate") ->
                "セキュリティエラーが発生しました"

            message.contains("404") ->
                "記事が見つかりませんでした"

            message.contains("403") ->
                "この記事へのアクセスが拒否されました"

            message.contains("500") || message.contains("502") || message.contains("503") ->
                "サーバーエラーが発生しました。時間をおいて再試行してください"

            else -> "記事の取得に失敗しました"
        }
    }

    private fun extractTitle(doc: Document): String {
        // Try various title sources
        return doc.select("meta[property=og:title]").attr("content").takeIf { it.isNotBlank() }
            ?: doc.select("meta[name=twitter:title]").attr("content").takeIf { it.isNotBlank() }
            ?: doc.title().takeIf { it.isNotBlank() }
            ?: "タイトルなし"
    }

    private fun extractPublishedDate(doc: Document): String? {
        // Try various date meta tags
        val dateSelectors = listOf(
            "meta[property=article:published_time]" to "content",
            "meta[name=pubdate]" to "content",
            "meta[name=publishdate]" to "content",
            "meta[name=date]" to "content",
            "meta[itemprop=datePublished]" to "content",
            "time[datetime]" to "datetime",
            "time[pubdate]" to "datetime"
        )

        for ((selector, attr) in dateSelectors) {
            val value = doc.select(selector).attr(attr).takeIf { it.isNotBlank() }
            if (value != null) {
                return formatDate(value)
            }
        }

        // Try JSON-LD
        val jsonLd = doc.select("script[type=application/ld+json]").html()
        val dateMatch = Regex(""""datePublished"\s*:\s*"([^"]+)"""").find(jsonLd)
        if (dateMatch != null) {
            return formatDate(dateMatch.groupValues[1])
        }

        return null
    }

    private fun formatDate(dateString: String): String {
        // ISO 8601をMM/dd形式に変換
        return try {
            val date = dateString.take(10) // Take YYYY-MM-DD part
            if (date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                val parts = date.split("-")
                "${parts[1].toInt()}/${parts[2].toInt()}"
            } else {
                dateString
            }
        } catch (e: Exception) {
            dateString
        }
    }

    private fun extractContent(doc: Document): String {
        // Remove unwanted elements
        doc.select("script, style, nav, header, footer, aside, .ads, .advertisement, .sidebar, .comments, .related").remove()

        // Try to find main content
        val contentSelectors = listOf(
            "article",
            "[role=main]",
            "main",
            ".post-content",
            ".entry-content",
            ".article-content",
            ".content",
            "#content",
            ".post-body",
            ".article-body"
        )

        for (selector in contentSelectors) {
            val element = doc.select(selector).first()
            if (element != null) {
                val text = element.text()
                if (text.length > 200) {
                    return cleanText(text)
                }
            }
        }

        // Fallback: use body content
        val bodyText = doc.body()?.text() ?: ""
        return cleanText(bodyText)
    }

    private fun cleanText(text: String): String {
        return text
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
            .take(MAX_CONTENT_LENGTH)
    }
}
