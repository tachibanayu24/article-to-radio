package com.tachibanayu24.articletoradio.api

import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.GenerateContentResponse
import com.google.ai.client.generativeai.type.Schema
import com.google.ai.client.generativeai.type.content
import com.google.ai.client.generativeai.type.generationConfig
import com.tachibanayu24.articletoradio.data.entity.DetailLevel
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class ScriptGenerationResult(
    val title: String,
    val summary: String,
    val script: String,
    val inputTokens: Int,
    val outputTokens: Int,
    val estimatedCostUsd: Double
)

@Singleton
class GeminiService @Inject constructor() {

    private var model: GenerativeModel? = null

    companion object {
        private const val MODEL_NAME = "gemini-3-flash"

        // Gemini 3 Flash pricing (per 1M tokens)
        private const val INPUT_COST_PER_MILLION = 0.50
        private const val OUTPUT_COST_PER_MILLION = 3.00
    }

    fun initialize(apiKey: String) {
        model = GenerativeModel(
            modelName = MODEL_NAME,
            apiKey = apiKey,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
            }
        )
    }

    suspend fun generateScript(
        articleContent: String,
        articleUrl: String,
        detailLevel: DetailLevel
    ): ScriptGenerationResult {
        val currentModel = model ?: throw IllegalStateException("Gemini API key not configured")

        val compressionGuide = when (detailLevel) {
            DetailLevel.BRIEF -> "元記事の約1/10程度の長さで、最重要ポイントのみを抽出"
            DetailLevel.MODERATE -> "元記事の約1/5程度の長さで、主要な内容をバランスよく"
            DetailLevel.DETAILED -> "元記事の約1/3程度の長さで、詳細な解説を含む"
        }

        val prompt = """
あなたはYouTubeの解説動画のナレーション台本を作成するライターです。
以下の記事を読み、ポップで親しみやすい口調の音声台本を作成してください。

## 指示
- 「〜だよ」「〜なんだ」「〜だね」のようなカジュアルで親しみやすい口調を使用
- $compressionGuide
- 聞いている人が理解しやすいよう、適度に間を取る箇所には「、」を多めに入れる
- 専門用語は簡単な言葉で補足説明を加える

## 記事URL
$articleUrl

## 記事内容
$articleContent

## 出力形式（JSON）
以下のJSON形式で出力してください:
{
  "title": "記事のタイトル（20文字以内）",
  "summary": "記事の概要（140文字以内）",
  "script": "音声台本のテキスト"
}
""".trimIndent()

        val response = currentModel.generateContent(content { text(prompt) })

        val usage = response.usageMetadata
        val inputTokens = usage?.promptTokenCount ?: 0
        val outputTokens = usage?.candidatesTokenCount ?: 0

        val estimatedCost = calculateCost(inputTokens, outputTokens)

        val jsonText = response.text ?: throw Exception("Empty response from Gemini")
        val parsed = parseScriptResponse(jsonText)

        Timber.d("Gemini usage - Input: $inputTokens tokens, Output: $outputTokens tokens, Cost: $${"%.6f".format(estimatedCost)}")

        return ScriptGenerationResult(
            title = parsed.title,
            summary = parsed.summary,
            script = parsed.script,
            inputTokens = inputTokens,
            outputTokens = outputTokens,
            estimatedCostUsd = estimatedCost
        )
    }

    suspend fun countTokens(text: String): Int {
        val currentModel = model ?: return 0
        return try {
            currentModel.countTokens(text).totalTokens
        } catch (e: Exception) {
            Timber.e(e, "Failed to count tokens")
            0
        }
    }

    private fun calculateCost(inputTokens: Int, outputTokens: Int): Double {
        val inputCost = (inputTokens / 1_000_000.0) * INPUT_COST_PER_MILLION
        val outputCost = (outputTokens / 1_000_000.0) * OUTPUT_COST_PER_MILLION
        return inputCost + outputCost
    }

    private fun parseScriptResponse(jsonText: String): ParsedScript {
        // Remove markdown code block if present
        val cleanJson = jsonText
            .replace("```json", "")
            .replace("```", "")
            .trim()

        // Simple JSON parsing (could use Gson for more robust parsing)
        val titleMatch = Regex(""""title"\s*:\s*"([^"]+)"""").find(cleanJson)
        val summaryMatch = Regex(""""summary"\s*:\s*"([^"]+)"""").find(cleanJson)
        val scriptMatch = Regex(""""script"\s*:\s*"((?:[^"\\]|\\.)*)"""").find(cleanJson)

        return ParsedScript(
            title = titleMatch?.groupValues?.get(1)?.unescapeJson() ?: "タイトルなし",
            summary = summaryMatch?.groupValues?.get(1)?.unescapeJson() ?: "",
            script = scriptMatch?.groupValues?.get(1)?.unescapeJson() ?: ""
        )
    }

    private fun String.unescapeJson(): String {
        return this
            .replace("\\n", "\n")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
    }

    private data class ParsedScript(
        val title: String,
        val summary: String,
        val script: String
    )
}
