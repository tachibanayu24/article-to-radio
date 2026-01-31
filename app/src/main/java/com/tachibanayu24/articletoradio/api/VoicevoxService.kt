package com.tachibanayu24.articletoradio.api

import com.tachibanayu24.articletoradio.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class Speaker(
    val id: Int,
    val name: String,
    val styleName: String
)

// キャラクターのプロンプト用情報
data class CharacterPromptInfo(
    val name: String,
    val description: String,
    val speechStyle: String,
    val examplePhrases: List<String>
)

// VOICEVOXキャラクターのプロンプト情報
object CharacterPrompts {
    private val characters = mapOf(
        "ずんだもん" to CharacterPromptInfo(
            name = "ずんだもん",
            description = "ずんだ餅の妖精。東北地方出身で、純粋で素直な性格。好奇心旺盛で、何でも「〜のだ」と言う。",
            speechStyle = "語尾に「〜のだ」「〜なのだ」をつける。「〜だよ」「〜だね」も使う。驚いたときは「なんと！」「すごいのだ！」",
            examplePhrases = listOf(
                "今日はこの記事を解説するのだ！",
                "これはすごいことなのだ！",
                "ここが重要なポイントなのだ",
                "残念なのだ...",
                "やったのだ！"
            )
        ),
        "四国めたん" to CharacterPromptInfo(
            name = "四国めたん",
            description = "四国出身のお嬢様。やや中二病気質で、ツンデレ気味。知的でクールな雰囲気。",
            speechStyle = "「〜ですわ」「〜ですの」などお嬢様口調。時々「〜なのよ」「〜だわ」も使う。ツンデレ的な言い回しが特徴。",
            examplePhrases = listOf(
                "この記事を解説してあげますわ",
                "これは興味深い内容ですわね",
                "ここが重要なポイントですのよ",
                "仕方ないですわね...",
                "素晴らしい成果ですわ！"
            )
        ),
        "春日部つむぎ" to CharacterPromptInfo(
            name = "春日部つむぎ",
            description = "埼玉県春日部市出身の女子高生。明るく元気でフレンドリー。ギャルっぽいノリ。",
            speechStyle = "「〜だよね」「〜じゃん」「マジで」などカジュアルな口調。明るくテンション高め。",
            examplePhrases = listOf(
                "今日はこの記事について話すよ〜！",
                "えー、マジですごくない？",
                "ここ超大事だから覚えといてね！",
                "ちょっと残念だよね...",
                "やったー！最高じゃん！"
            )
        ),
        "雨晴はう" to CharacterPromptInfo(
            name = "雨晴はう",
            description = "虚弱体質だけど頑張り屋さん。おっとりしていて優しい性格。",
            speechStyle = "「〜です」「〜ですね」など丁寧語。おっとりした話し方で「えっと」「あの」をよく使う。",
            examplePhrases = listOf(
                "えっと、この記事を解説しますね",
                "わぁ、これはすごいですね",
                "ここが大切なところです",
                "あの、残念なお知らせです...",
                "よかったです〜"
            )
        )
    )

    fun getPromptInfo(characterName: String): CharacterPromptInfo {
        return characters[characterName] ?: characters["ずんだもん"]!!
    }

    fun getAvailableCharacters(): List<String> = characters.keys.toList()
}

// 感情ごとの音声パラメータ
data class EmotionParams(
    val speedScale: Float = 1.25f,
    val pitchScale: Float = 0.0f,
    val intonationScale: Float = 1.0f,
    val volumeScale: Float = 1.0f
)

// セグメントのタイムライン情報
data class SegmentTimeline(
    val text: String,
    val emotion: Emotion,
    val startMs: Long,
    val endMs: Long
)

// 合成結果（音声データ + タイムライン）
data class SynthesisResult(
    val audioData: ByteArray,
    val timeline: List<SegmentTimeline>
)

@Singleton
class VoicevoxService @Inject constructor() {

    private var baseUrl: String = BuildConfig.VOICEVOX_URL.ifBlank { "http://localhost:50021" }
    private var selectedSpeakerId: Int = 3 // Default: ずんだもん (ノーマル)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    companion object {
        // VOICEVOX speaker IDs
        val SPEAKERS = listOf(
            Speaker(3, "ずんだもん", "ノーマル"),
            Speaker(1, "ずんだもん", "あまあま"),
            Speaker(7, "ずんだもん", "ツンツン"),
            Speaker(5, "ずんだもん", "セクシー"),
            Speaker(22, "ずんだもん", "ささやき"),
            Speaker(38, "ずんだもん", "ヒソヒソ"),
            Speaker(2, "四国めたん", "ノーマル"),
            Speaker(0, "四国めたん", "あまあま"),
            Speaker(6, "四国めたん", "ツンツン"),
            Speaker(4, "四国めたん", "セクシー"),
            Speaker(36, "四国めたん", "ささやき"),
            Speaker(37, "四国めたん", "ヒソヒソ"),
            Speaker(8, "春日部つむぎ", "ノーマル"),
            Speaker(10, "雨晴はう", "ノーマル")
        )

        // キャラクターIDからVOICEVOX名へのマッピング
        private val CHARACTER_ID_TO_NAME = mapOf(
            "zundamon" to "ずんだもん",
            "metan" to "四国めたん",
            "tsumugi" to "春日部つむぎ",
            "hau" to "雨晴はう"
        )

        fun getVoicevoxNameFromCharacterId(characterId: String): String {
            return CHARACTER_ID_TO_NAME[characterId] ?: "ずんだもん"
        }

        // 感情ごとのパラメータマッピング
        val EMOTION_PARAMS = mapOf(
            Emotion.NEUTRAL to EmotionParams(
                speedScale = 1.25f,
                pitchScale = 0.0f,
                intonationScale = 1.0f
            ),
            Emotion.EXCITED to EmotionParams(
                speedScale = 1.35f,
                pitchScale = 0.08f,
                intonationScale = 1.4f
            ),
            Emotion.SERIOUS to EmotionParams(
                speedScale = 1.15f,
                pitchScale = -0.05f,
                intonationScale = 0.85f
            ),
            Emotion.HAPPY to EmotionParams(
                speedScale = 1.3f,
                pitchScale = 0.1f,
                intonationScale = 1.3f
            ),
            Emotion.SAD to EmotionParams(
                speedScale = 1.1f,
                pitchScale = -0.08f,
                intonationScale = 0.75f
            ),
            Emotion.QUESTION to EmotionParams(
                speedScale = 1.2f,
                pitchScale = 0.05f,
                intonationScale = 1.2f
            )
        )

        fun findSpeakerByName(name: String): Speaker? {
            return SPEAKERS.find { it.name == name && it.styleName == "ノーマル" }
        }
    }

    fun configure(url: String, speakerName: String) {
        baseUrl = url.trimEnd('/')
        selectedSpeakerId = findSpeakerByName(speakerName)?.id ?: 3
        Timber.d("VOICEVOX configured: url=$baseUrl, speaker=$speakerName (id=$selectedSpeakerId)")
    }

    fun setSpeaker(speakerName: String) {
        selectedSpeakerId = findSpeakerByName(speakerName)?.id ?: 3
        Timber.d("VOICEVOX speaker set: $speakerName (id=$selectedSpeakerId)")
    }

    // セグメントリストを合成してWAVを結合（タイムライン情報付き）
    suspend fun synthesizeSegmentsWithTimeline(
        segments: List<ScriptSegment>,
        pronunciations: List<Pronunciation> = emptyList()
    ): SynthesisResult {
        if (segments.isEmpty()) {
            throw Exception("No segments to synthesize")
        }

        Timber.d("Synthesizing ${segments.size} segments with emotion parameters")
        if (pronunciations.isNotEmpty()) {
            Timber.d("Applying ${pronunciations.size} pronunciation rules")
        }

        val audioChunks = mutableListOf<ByteArray>()
        val timeline = mutableListOf<SegmentTimeline>()
        var currentTimeMs = 0L

        segments.forEachIndexed { index, segment ->
            val params = EMOTION_PARAMS[segment.emotion] ?: EMOTION_PARAMS[Emotion.NEUTRAL]!!
            Timber.d("  Segment $index [${segment.emotion}]: speed=${params.speedScale}, pitch=${params.pitchScale}, intonation=${params.intonationScale}")

            // 発音辞書を適用（音声合成用）
            val textForSynthesis = applyPronunciations(segment.text, pronunciations)
            if (textForSynthesis != segment.text) {
                Timber.d("  Applied pronunciations: ${segment.text.take(30)} -> ${textForSynthesis.take(30)}")
            }

            val audioData = synthesizeWithParams(textForSynthesis, params)
            val durationMs = calculateWavDurationMs(audioData)

            // タイムラインには元のテキストを保持（画面表示用）
            timeline.add(SegmentTimeline(
                text = segment.text,
                emotion = segment.emotion,
                startMs = currentTimeMs,
                endMs = currentTimeMs + durationMs
            ))

            Timber.d("  Segment $index duration: ${durationMs}ms (${currentTimeMs}ms - ${currentTimeMs + durationMs}ms)")
            currentTimeMs += durationMs

            audioChunks.add(audioData)
        }

        return SynthesisResult(
            audioData = combineWavFiles(audioChunks),
            timeline = timeline
        )
    }

    // 発音辞書をテキストに適用（大文字小文字を区別しない）
    private fun applyPronunciations(text: String, pronunciations: List<Pronunciation>): String {
        if (pronunciations.isEmpty()) return text

        var result = text
        pronunciations.forEach { p ->
            // 大文字小文字を区別しない置換
            result = result.replace(Regex("(?i)${Regex.escape(p.word)}"), p.reading)
        }
        return result
    }

    // 後方互換用：タイムラインなしでByteArrayのみ返す
    suspend fun synthesizeSegments(segments: List<ScriptSegment>): ByteArray {
        return synthesizeSegmentsWithTimeline(segments).audioData
    }

    // WAVファイルの長さをミリ秒で計算
    private fun calculateWavDurationMs(wavData: ByteArray): Long {
        if (wavData.size < 44) return 0

        val buffer = ByteBuffer.wrap(wavData).order(ByteOrder.LITTLE_ENDIAN)
        buffer.position(22)
        val numChannels = buffer.short.toInt()
        val sampleRate = buffer.int
        buffer.position(34)
        val bitsPerSample = buffer.short.toInt()

        val dataSize = wavData.size - 44
        val bytesPerSample = numChannels * bitsPerSample / 8

        return if (bytesPerSample > 0 && sampleRate > 0) {
            (dataSize * 1000L) / (sampleRate * bytesPerSample)
        } else {
            0
        }
    }

    // 後方互換用：単一テキストを合成
    suspend fun synthesize(text: String): ByteArray {
        val params = EMOTION_PARAMS[Emotion.NEUTRAL]!!
        return synthesizeWithParams(text, params)
    }

    private suspend fun synthesizeWithParams(text: String, params: EmotionParams): ByteArray {
        // Step 1: Create audio query
        val queryRequest = Request.Builder()
            .url("$baseUrl/audio_query?text=${java.net.URLEncoder.encode(text, "UTF-8")}&speaker=$selectedSpeakerId")
            .post("".toRequestBody("application/json".toMediaType()))
            .build()

        val queryResponse = client.newCall(queryRequest).execute()
        if (!queryResponse.isSuccessful) {
            throw Exception("Failed to create audio query: ${queryResponse.code}")
        }

        val audioQuery = queryResponse.body?.string()
            ?: throw Exception("Empty audio query response")

        // Apply emotion parameters
        var modifiedQuery = audioQuery
            .replace(Regex(""""speedScale"\s*:\s*[\d.]+"""), """"speedScale": ${params.speedScale}""")
            .replace(Regex(""""pitchScale"\s*:\s*[-\d.]+"""), """"pitchScale": ${params.pitchScale}""")
            .replace(Regex(""""intonationScale"\s*:\s*[\d.]+"""), """"intonationScale": ${params.intonationScale}""")
            .replace(Regex(""""volumeScale"\s*:\s*[\d.]+"""), """"volumeScale": ${params.volumeScale}""")

        // Step 2: Synthesize audio
        val synthesisRequest = Request.Builder()
            .url("$baseUrl/synthesis?speaker=$selectedSpeakerId")
            .post(modifiedQuery.toRequestBody("application/json".toMediaType()))
            .build()

        val synthesisResponse = client.newCall(synthesisRequest).execute()
        if (!synthesisResponse.isSuccessful) {
            throw Exception("Failed to synthesize audio: ${synthesisResponse.code}")
        }

        return synthesisResponse.body?.bytes()
            ?: throw Exception("Empty synthesis response")
    }

    // 複数のWAVファイルを結合
    private fun combineWavFiles(wavChunks: List<ByteArray>): ByteArray {
        if (wavChunks.size == 1) {
            return wavChunks[0]
        }

        // WAVファイルのヘッダーは44バイト
        val headerSize = 44

        // 全てのオーディオデータを結合
        val audioDataStream = ByteArrayOutputStream()
        wavChunks.forEach { wav ->
            if (wav.size > headerSize) {
                audioDataStream.write(wav, headerSize, wav.size - headerSize)
            }
        }
        val combinedAudioData = audioDataStream.toByteArray()

        // 最初のWAVからヘッダー情報を取得して新しいヘッダーを作成
        val firstWav = wavChunks[0]
        val buffer = ByteBuffer.wrap(firstWav).order(ByteOrder.LITTLE_ENDIAN)

        // ヘッダーから必要な情報を読み取る
        buffer.position(22)
        val numChannels = buffer.short
        val sampleRate = buffer.int
        buffer.position(34)
        val bitsPerSample = buffer.short

        // 新しいWAVファイルを作成
        val outputStream = ByteArrayOutputStream()

        // RIFF header
        outputStream.write("RIFF".toByteArray())
        outputStream.write(intToBytes(36 + combinedAudioData.size))
        outputStream.write("WAVE".toByteArray())

        // fmt chunk
        outputStream.write("fmt ".toByteArray())
        outputStream.write(intToBytes(16)) // chunk size
        outputStream.write(shortToBytes(1)) // audio format (PCM)
        outputStream.write(shortToBytes(numChannels.toInt()))
        outputStream.write(intToBytes(sampleRate))
        val byteRate = sampleRate * numChannels * bitsPerSample / 8
        outputStream.write(intToBytes(byteRate))
        val blockAlign = numChannels * bitsPerSample / 8
        outputStream.write(shortToBytes(blockAlign.toInt()))
        outputStream.write(shortToBytes(bitsPerSample.toInt()))

        // data chunk
        outputStream.write("data".toByteArray())
        outputStream.write(intToBytes(combinedAudioData.size))
        outputStream.write(combinedAudioData)

        return outputStream.toByteArray()
    }

    private fun intToBytes(value: Int): ByteArray {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
    }

    private fun shortToBytes(value: Int): ByteArray {
        return ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()
    }

    suspend fun checkConnection(): Boolean {
        return try {
            val request = Request.Builder()
                .url("$baseUrl/version")
                .get()
                .build()

            val response = client.newCall(request).execute()
            response.isSuccessful
        } catch (e: Exception) {
            Timber.e(e, "VOICEVOX connection check failed")
            false
        }
    }
}
