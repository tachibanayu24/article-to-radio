package com.tachibanayu24.articletoradio.api

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import com.tachibanayu24.articletoradio.data.entity.DetailLevel
import timber.log.Timber
import com.tachibanayu24.articletoradio.api.CharacterPrompts
import javax.inject.Inject
import javax.inject.Singleton

// 感情タイプ
enum class Emotion {
    NEUTRAL,    // 通常
    EXCITED,    // 興奮・驚き
    SERIOUS,    // 真剣・重要
    HAPPY,      // 嬉しい・楽しい
    SAD,        // 悲しい・残念
    QUESTION    // 疑問
}

// セグメント（感情付きテキスト）
data class ScriptSegment(
    val text: String,
    val emotion: Emotion
)

data class ScriptGenerationResult(
    val title: String,
    val summary: String,
    val script: String,  // 後方互換用（全テキスト結合）
    val segments: List<ScriptSegment>,
    val inputTokens: Int,
    val outputTokens: Int,
    val estimatedCostUsd: Double
)

@Singleton
class GeminiService @Inject constructor() {

    // レスポンススキーマの定義
    private val responseSchema = Schema.obj(
        mapOf(
            "title" to Schema.string("記事のタイトル（20文字以内）"),
            "summary" to Schema.string("記事の概要（140文字以内）"),
            "segments" to Schema.array(
                Schema.obj(
                    mapOf(
                        "text" to Schema.string("セグメントのテキスト"),
                        "emotion" to Schema.enumeration(
                            listOf("neutral", "excited", "serious", "happy", "sad", "question"),
                            "感情タイプ"
                        )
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
                responseSchema = this@GeminiService.responseSchema
            }
        )
    }

    companion object {
        // Gemini 3 Flash (preview)
        private const val MODEL_NAME = "gemini-3-flash-preview"

        // Gemini 3 Flash pricing (per 1M tokens) - 推定値
        private const val INPUT_COST_PER_MILLION = 0.10
        private const val OUTPUT_COST_PER_MILLION = 0.40
    }

    suspend fun generateScript(
        articleContent: String,
        articleUrl: String,
        detailLevel: DetailLevel,
        characterName: String = "ずんだもん"
    ): ScriptGenerationResult {

        val compressionGuide = when (detailLevel) {
            DetailLevel.BRIEF -> "元記事の約1/10程度の長さで、最重要ポイントのみを抽出"
            DetailLevel.MODERATE -> "元記事の約1/5程度の長さで、主要な内容をバランスよく"
            DetailLevel.DETAILED -> "元記事の約1/3程度の長さで、詳細な解説を含む"
        }

        val character = CharacterPrompts.getPromptInfo(characterName)
        val examplePhrasesText = character.examplePhrases.joinToString("\n") { "  - 「$it」" }

        val prompt = """
あなたはYouTubeの解説動画のナレーション台本を作成するライターです。
今回は「${character.name}」というキャラクターとして台本を作成してください。

## キャラクター設定
- 名前: ${character.name}
- 性格・設定: ${character.description}
- 話し方の特徴: ${character.speechStyle}
- セリフ例:
$examplePhrasesText

## 指示
- 上記キャラクターの口調・語尾を徹底して再現してください
- $compressionGuide
- 聞いている人が理解しやすいよう、適度に間を取る箇所には「、」を多めに入れる
- 専門用語は簡単な言葉で補足説明を加える

## セグメント分割のルール
- 台本は複数のセグメントに分割し、各セグメントに感情を指定する
- セグメントは「話題のまとまり」で区切る（3〜5文程度が目安）
- 1文ごとに細かく区切らない。自然な段落単位で分ける

## 感情タイプの使い分け（重要）
**基本原則**: neutralを全体の70〜80%使用し、他の感情は控えめに

- neutral: 基本の語り。説明、解説、つなぎはすべてこれ
- excited: 本当に驚くべき事実や画期的な内容のときだけ
- serious: 記事の最重要ポイント、警告、注意喚起のときだけ
- happy: 明確に良いニュースや成功事例のときだけ
- sad: 明確に悪いニュースや失敗事例のときだけ
- question: リスナーに問いかける演出のときだけ

**NG例**: 普通の説明にexcited、単なる事実にserious
**OK例**: 導入→neutral、本題→neutral、重要ポイント→serious、結論→neutral

## 記事URL
$articleUrl

## 記事内容
$articleContent
""".trimIndent()

        val response = model.generateContent(prompt)

        val usage = response.usageMetadata
        val inputTokens = usage?.promptTokenCount ?: 0
        val outputTokens = usage?.candidatesTokenCount ?: 0

        val estimatedCost = calculateCost(inputTokens, outputTokens)

        val jsonText = response.text ?: throw Exception("Empty response from Gemini")
        val parsed = parseScriptResponse(jsonText)

        Timber.d("Gemini usage - Input: $inputTokens tokens, Output: $outputTokens tokens, Cost: $${"%.6f".format(estimatedCost)}")
        Timber.d("Generated title: ${parsed.title}")
        Timber.d("Generated summary: ${parsed.summary}")
        Timber.d("Generated segments: ${parsed.segments.size}")
        parsed.segments.forEachIndexed { index, segment ->
            Timber.d("  Segment $index [${segment.emotion}]: ${segment.text.take(50)}...")
        }

        val fullScript = parsed.segments.joinToString("\n") { it.text }

        return ScriptGenerationResult(
            title = parsed.title,
            summary = parsed.summary,
            script = fullScript,
            segments = parsed.segments,
            inputTokens = inputTokens,
            outputTokens = outputTokens,
            estimatedCostUsd = estimatedCost
        )
    }

    suspend fun countTokens(text: String): Int {
        return try {
            model.countTokens(text).totalTokens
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

        val titleMatch = Regex(""""title"\s*:\s*"([^"]+)"""").find(cleanJson)
        val summaryMatch = Regex(""""summary"\s*:\s*"([^"]+)"""").find(cleanJson)

        // Parse segments array
        val segments = mutableListOf<ScriptSegment>()
        val segmentPattern = Regex("""\{\s*"text"\s*:\s*"((?:[^"\\]|\\.)*)"\s*,\s*"emotion"\s*:\s*"(\w+)"\s*\}""")
        segmentPattern.findAll(cleanJson).forEach { match ->
            val text = match.groupValues[1].unescapeJson()
            val emotionStr = match.groupValues[2]
            val emotion = try {
                Emotion.valueOf(emotionStr.uppercase())
            } catch (e: Exception) {
                Emotion.NEUTRAL
            }
            segments.add(ScriptSegment(text, emotion))
        }

        // Fallback: if no segments found, try old format
        if (segments.isEmpty()) {
            val scriptMatch = Regex(""""script"\s*:\s*"((?:[^"\\]|\\.)*)"""").find(cleanJson)
            val script = scriptMatch?.groupValues?.get(1)?.unescapeJson() ?: ""
            if (script.isNotBlank()) {
                segments.add(ScriptSegment(script, Emotion.NEUTRAL))
            }
        }

        return ParsedScript(
            title = titleMatch?.groupValues?.get(1)?.unescapeJson() ?: "タイトルなし",
            summary = summaryMatch?.groupValues?.get(1)?.unescapeJson() ?: "",
            segments = segments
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
        val segments: List<ScriptSegment>
    )
}
