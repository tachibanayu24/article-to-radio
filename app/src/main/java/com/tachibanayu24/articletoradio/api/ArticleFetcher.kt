package com.tachibanayu24.articletoradio.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class ArticleContent(
    val title: String,
    val content: String,
    val url: String
)

@Singleton
class ArticleFetcher @Inject constructor() {

    companion object {
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        private const val TIMEOUT_MS = 30000
    }

    suspend fun fetch(url: String): ArticleContent = withContext(Dispatchers.IO) {
        try {
            val doc = Jsoup.connect(url)
                .userAgent(USER_AGENT)
                .timeout(TIMEOUT_MS)
                .get()

            val title = extractTitle(doc)
            val content = extractContent(doc)

            Timber.d("Fetched article: $title (${content.length} chars)")

            ArticleContent(
                title = title,
                content = content,
                url = url
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to fetch article: $url")
            throw Exception("記事の取得に失敗しました: ${e.message}")
        }
    }

    private fun extractTitle(doc: Document): String {
        // Try various title sources
        return doc.select("meta[property=og:title]").attr("content").takeIf { it.isNotBlank() }
            ?: doc.select("meta[name=twitter:title]").attr("content").takeIf { it.isNotBlank() }
            ?: doc.title().takeIf { it.isNotBlank() }
            ?: "タイトルなし"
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
            .take(50000) // Limit to prevent extremely long articles
    }
}
