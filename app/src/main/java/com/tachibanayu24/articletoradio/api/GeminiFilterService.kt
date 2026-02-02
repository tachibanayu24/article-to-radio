package com.tachibanayu24.articletoradio.api

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import com.google.gson.Gson
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class FilteredArticle(
    val index: Int,
    val reason: String
)

data class FilterResult(
    val selectedArticles: List<FilteredArticle>,
    val inputTokens: Int,
    val outputTokens: Int
)

@Singleton
class GeminiFilterService @Inject constructor() {

    private val responseSchema = Schema.obj(
        mapOf(
            "selectedArticles" to Schema.array(
                Schema.obj(
                    mapOf(
                        "index" to Schema.integer("選択した記事のインデックス（0始まり）"),
                        "reason" to Schema.string("この記事を選んだ理由（50文字以内）")
                    )
                )
            )
        )
    )

    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@GeminiFilterService.responseSchema
            }
        )
    }

    companion object {
        private const val MODEL_NAME = "gemini-2.0-flash"
    }

    /**
     * 記事リストから関連性の高い記事を選定
     *
     * @param articles RSS から取得した記事リスト
     * @param keywords 選定基準となるキーワード
     * @param maxSelect 選択する最大記事数
     * @return 選定結果
     */
    suspend fun filterArticles(
        articles: List<RssArticle>,
        keywords: List<String>,
        maxSelect: Int = 3
    ): FilterResult {
        if (articles.isEmpty()) {
            return FilterResult(emptyList(), 0, 0)
        }

        val articlesText = articles.mapIndexed { index, article ->
            "[$index] ${article.title} (出典: ${article.source})"
        }.joinToString("\n")

        val keywordsText = keywords.joinToString("、")

        val prompt = """
あなたはニュース記事のキュレーターです。
以下の記事一覧から、指定されたテーマに最も関連性が高く、興味深い記事を${maxSelect}件選んでください。

## 選定基準
- テーマ: $keywordsText
- 重複した内容の記事は避ける
- 具体的な事例やデータを含む記事を優先
- タイトルが魅力的で内容が充実していそうな記事を選ぶ

## 記事一覧
$articlesText

## 出力形式
選んだ記事のインデックス番号と、選んだ理由を簡潔に説明してください。
""".trimIndent()

        return try {
            val response = model.generateContent(prompt)

            val usage = response.usageMetadata
            val inputTokens = usage?.promptTokenCount ?: 0
            val outputTokens = usage?.candidatesTokenCount ?: 0

            val jsonText = response.text ?: return FilterResult(emptyList(), inputTokens, outputTokens)
            val parsed = parseFilterResponse(jsonText)

            Timber.d("Gemini filter - Input: $inputTokens tokens, Output: $outputTokens tokens")
            Timber.d("Selected ${parsed.size} articles")
            parsed.forEach { article ->
                Timber.d("  [${article.index}] ${article.reason}")
            }

            FilterResult(parsed, inputTokens, outputTokens)
        } catch (e: Exception) {
            Timber.e(e, "Failed to filter articles with Gemini")
            FilterResult(emptyList(), 0, 0)
        }
    }

    private fun parseFilterResponse(jsonText: String): List<FilteredArticle> {
        val cleanJson = jsonText
            .replace("```json", "")
            .replace("```", "")
            .trim()

        return try {
            val gson = Gson()
            val response = gson.fromJson(cleanJson, FilterResponseDto::class.java)

            response.selectedArticles?.map { article ->
                FilteredArticle(
                    index = article.index,
                    reason = article.reason
                )
            } ?: emptyList()
        } catch (e: Exception) {
            Timber.e(e, "Failed to parse filter response")
            emptyList()
        }
    }

    private data class FilterResponseDto(
        val selectedArticles: List<FilteredArticleDto>?
    )

    private data class FilteredArticleDto(
        val index: Int,
        val reason: String
    )
}
