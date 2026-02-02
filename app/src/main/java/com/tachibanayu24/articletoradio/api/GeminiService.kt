package com.tachibanayu24.articletoradio.api

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import com.tachibanayu24.articletoradio.data.entity.DetailLevel
import timber.log.Timber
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

// 英語→読み仮名の変換ペア
data class Pronunciation(
    val word: String,    // 元の英語: "CLAUDE"
    val reading: String  // 読み仮名: "クロード"
)

data class ScriptGenerationResult(
    val title: String,
    val summary: String,
    val script: String,  // 後方互換用（全テキスト結合）
    val segments: List<ScriptSegment>,
    val pronunciations: List<Pronunciation>,  // 英語読み仮名リスト
    val inputTokens: Int,
    val outputTokens: Int,
    val estimatedCostUsd: Double
)

/**
 * Gemini APIを使用して記事から解説台本を生成するサービス
 */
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
            ),
            "pronunciations" to Schema.array(
                Schema.obj(
                    mapOf(
                        "word" to Schema.string("英語の単語・略語（大文字表記）"),
                        "reading" to Schema.string("日本語の読み仮名（カタカナ）")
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
        // Gemini 3 Pro
        private const val MODEL_NAME = "gemini-3-pro-preview"

        // Gemini 3 Pro pricing (per 1M tokens, ≤200K context)
        private const val INPUT_COST_PER_MILLION = 2.00
        private const val OUTPUT_COST_PER_MILLION = 12.00
    }

    /**
     * 記事から解説台本を生成する
     *
     * @param articleContent 記事の本文
     * @param articleUrl 記事のURL
     * @param detailLevel 解説の詳細度
     * @param characterName キャラクター名（VOICEVOXスピーカー名）
     * @return 生成された台本とメタデータ
     * @throws Exception 生成に失敗した場合
     */
    suspend fun generateScript(
        articleContent: String,
        articleUrl: String,
        detailLevel: DetailLevel,
        characterName: String = "ずんだもん"
    ): ScriptGenerationResult {

        val compressionGuide = when (detailLevel) {
            DetailLevel.BRIEF -> "記事の核心部分（結論・最重要ポイント）を解説。補足や具体例は最小限に"
            DetailLevel.MODERATE -> "記事の主要ポイントをすべて解説。重要な具体例や根拠も含める"
            DetailLevel.DETAILED -> "記事のほぼ全内容を解説。背景説明や考察、補足情報も加えて丁寧に"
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

## 想定視聴者

- ある程度その分野に興味・知識がある人
- 初心者向けに過度に噛み砕くようなことはしない
- 定量的なデータはできるだけ正確に伝える
- その記事の本質や革新はできるだけそのまま伝える

## 情報の網羅率（重要）
- **$compressionGuide**
- 数字、固有名詞、技術的な詳細は省略しない
- 論理の流れ（前提→主張→根拠→結論）を維持する

## 話し方
- キャラクターの口調・語尾を徹底して再現
- 適度に間を取る箇所には「、」を入れる

## セグメント分割のルール（重要）
- 台本は複数のセグメントに分割し、各セグメントに感情を指定する
- **1セグメント = 1文**（句点「。」で区切る）
- 必ず1文ごとに新しいセグメントにする
- 複数の文を1つのセグメントにまとめない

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

## 英語の読み仮名（重要）
台本中の英語・略語は音声合成で正しく読み上げられるよう、**別途**読み仮名リストを作成してください。
- 台本中に出現するすべての英語・略語をリストアップ
- wordには元の表記（大文字）、readingにはカタカナ読みを指定
- 例: {"word": "CLAUDE", "reading": "クロード"}, {"word": "API", "reading": "エーピーアイ"}
- 一般的な英単語も含める（例: AI→エーアイ、iOS→アイオーエス）

**重要**: 台本のテキスト(segments)には英語をそのまま書いてください。
「TAM（タム）」のようにカッコで読み仮名を併記しないでください。
読み仮名はpronunciationsリストにのみ記載します。

## 記事URL
$articleUrl

## 記事内容
$articleContent
""".trimIndent()

        val response = try {
            model.generateContent(prompt)
        } catch (e: Exception) {
            Timber.e(e, "Gemini API call failed")
            throw Exception(toUserFriendlyMessage(e), e)
        }

        val usage = response.usageMetadata
        val inputTokens = usage?.promptTokenCount ?: 0
        val outputTokens = usage?.candidatesTokenCount ?: 0

        val estimatedCost = calculateCost(inputTokens, outputTokens)

        val jsonText = response.text
            ?: throw Exception("台本の生成に失敗しました。時間をおいて再試行してください")
        val parsed = parseScriptResponse(jsonText)

        Timber.d("Gemini usage - Input: $inputTokens tokens, Output: $outputTokens tokens, Cost: $${"%.6f".format(estimatedCost)}")
        Timber.d("Generated title: ${parsed.title}")
        Timber.d("Generated summary: ${parsed.summary}")
        Timber.d("Generated segments: ${parsed.segments.size}")
        parsed.segments.forEachIndexed { index, segment ->
            Timber.d("  Segment $index [${segment.emotion}]: ${segment.text.take(50)}...")
        }
        Timber.d("Generated pronunciations: ${parsed.pronunciations.size}")
        parsed.pronunciations.forEach { p ->
            Timber.d("  ${p.word} -> ${p.reading}")
        }

        val fullScript = parsed.segments.joinToString("\n") { it.text }

        return ScriptGenerationResult(
            title = parsed.title,
            summary = parsed.summary,
            script = fullScript,
            segments = parsed.segments,
            pronunciations = parsed.pronunciations,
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

        return try {
            val gson = Gson()
            val response = gson.fromJson(cleanJson, GeminiScriptResponse::class.java)

            val segments = response.segments?.mapNotNull { seg ->
                val emotion = try {
                    Emotion.valueOf(seg.emotion.uppercase())
                } catch (e: Exception) {
                    Timber.w("Unknown emotion type: ${seg.emotion}, defaulting to NEUTRAL")
                    Emotion.NEUTRAL
                }
                ScriptSegment(seg.text, emotion)
            } ?: emptyList()

            val pronunciations = response.pronunciations?.map { p ->
                Pronunciation(p.word, p.reading)
            } ?: emptyList()

            ParsedScript(
                title = response.title ?: "タイトルなし",
                summary = response.summary ?: "",
                segments = segments,
                pronunciations = pronunciations
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to parse Gemini response with Gson, falling back to regex")
            parseScriptResponseFallback(cleanJson)
        }
    }

    /**
     * Gsonパースに失敗した場合のフォールバック（Regexベース）
     */
    private fun parseScriptResponseFallback(cleanJson: String): ParsedScript {
        val titleMatch = Regex(""""title"\s*:\s*"([^"]+)"""").find(cleanJson)
        val summaryMatch = Regex(""""summary"\s*:\s*"([^"]+)"""").find(cleanJson)

        val segments = mutableListOf<ScriptSegment>()
        val segmentPattern = Regex("""\{\s*"text"\s*:\s*"((?:[^"\\]|\\.)*)"\s*,\s*"emotion"\s*:\s*"(\w+)"\s*\}""")
        segmentPattern.findAll(cleanJson).forEach { match ->
            val text = match.groupValues[1].unescapeJson()
            val emotionStr = match.groupValues[2]
            val emotion = try {
                Emotion.valueOf(emotionStr.uppercase())
            } catch (e: Exception) {
                Timber.w("Unknown emotion type: $emotionStr, defaulting to NEUTRAL")
                Emotion.NEUTRAL
            }
            segments.add(ScriptSegment(text, emotion))
        }

        if (segments.isEmpty()) {
            val scriptMatch = Regex(""""script"\s*:\s*"((?:[^"\\]|\\.)*)"""").find(cleanJson)
            val script = scriptMatch?.groupValues?.get(1)?.unescapeJson() ?: ""
            if (script.isNotBlank()) {
                segments.add(ScriptSegment(script, Emotion.NEUTRAL))
            }
        }

        val pronunciations = mutableListOf<Pronunciation>()
        val pronunciationPattern = Regex("""\{\s*"word"\s*:\s*"([^"]+)"\s*,\s*"reading"\s*:\s*"([^"]+)"\s*\}""")
        pronunciationPattern.findAll(cleanJson).forEach { match ->
            pronunciations.add(Pronunciation(
                word = match.groupValues[1],
                reading = match.groupValues[2]
            ))
        }

        return ParsedScript(
            title = titleMatch?.groupValues?.get(1)?.unescapeJson() ?: "タイトルなし",
            summary = summaryMatch?.groupValues?.get(1)?.unescapeJson() ?: "",
            segments = segments,
            pronunciations = pronunciations
        )
    }

    private fun String.unescapeJson(): String {
        return this
            .replace("\\n", "\n")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
    }

    // Gson用のデータクラス
    private data class GeminiScriptResponse(
        val title: String?,
        val summary: String?,
        val segments: List<SegmentDto>?,
        val pronunciations: List<PronunciationDto>?
    )

    private data class SegmentDto(
        val text: String,
        val emotion: String
    )

    private data class PronunciationDto(
        val word: String,
        val reading: String
    )

    private data class ParsedScript(
        val title: String,
        val summary: String,
        val segments: List<ScriptSegment>,
        val pronunciations: List<Pronunciation>
    )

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

            message.contains("timeout", ignoreCase = true) ->
                "接続がタイムアウトしました。時間をおいて再試行してください"

            message.contains("quota", ignoreCase = true) ||
            message.contains("rate limit", ignoreCase = true) ->
                "APIの利用制限に達しました。時間をおいて再試行してください"

            message.contains("401") || message.contains("403") ||
            message.contains("authentication", ignoreCase = true) ->
                "API認証エラーが発生しました"

            message.contains("500") || message.contains("502") || message.contains("503") ->
                "サーバーエラーが発生しました。時間をおいて再試行してください"

            message.contains("safety", ignoreCase = true) ||
            message.contains("blocked", ignoreCase = true) ->
                "コンテンツがブロックされました。別の記事をお試しください"

            else -> "台本の生成に失敗しました"
        }
    }
}
