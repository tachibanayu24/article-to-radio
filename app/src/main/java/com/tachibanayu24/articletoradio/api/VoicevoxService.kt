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

    private val baseUrl: String = BuildConfig.VOICEVOX_URL.ifBlank { "http://localhost:50021" }.trimEnd('/')

    companion object {
        private val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        private const val DEFAULT_SPEAKER_ID = 3 // ずんだもん (ノーマル)
        private const val WAV_HEADER_SIZE = 44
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
                pitchScale = 0.05f,
                intonationScale = 1.25f
            ),
            Emotion.SERIOUS to EmotionParams(
                speedScale = 1.15f,
                pitchScale = -0.05f,
                intonationScale = 0.85f
            ),
            Emotion.HAPPY to EmotionParams(
                speedScale = 1.3f,
                pitchScale = 0.05f,
                intonationScale = 1.18f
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

    /**
     * セグメントリストを音声合成してWAVファイルを結合する
     *
     * @param segments 感情付きテキストセグメントのリスト
     * @param pronunciations 英語→読み仮名の変換辞書
     * @param speakerName スピーカー名（例: "ずんだもん"）
     * @return 結合された音声データとタイムライン情報
     * @throws Exception 音声合成に失敗した場合
     */
    suspend fun synthesizeSegmentsWithTimeline(
        segments: List<ScriptSegment>,
        pronunciations: List<Pronunciation> = emptyList(),
        speakerName: String = "ずんだもん"
    ): SynthesisResult {
        val speakerId = findSpeakerByName(speakerName)?.id ?: DEFAULT_SPEAKER_ID
        Timber.d("Using speaker: $speakerName (id=$speakerId)")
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

            val audioData = synthesizeWithParams(textForSynthesis, params, speakerId)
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

    /**
     * セグメントリストを音声合成（タイムラインなし）
     * @param segments 感情付きテキストセグメントのリスト
     * @param speakerName スピーカー名
     * @return 結合された音声データ
     */
    suspend fun synthesizeSegments(
        segments: List<ScriptSegment>,
        speakerName: String = "ずんだもん"
    ): ByteArray {
        return synthesizeSegmentsWithTimeline(segments, emptyList(), speakerName).audioData
    }

    /**
     * WAVファイルの長さをミリ秒で計算
     * @param wavData WAVファイルのバイト配列
     * @return 長さ（ミリ秒）
     */
    private fun calculateWavDurationMs(wavData: ByteArray): Long {
        if (wavData.size < WAV_HEADER_SIZE) return 0

        val buffer = ByteBuffer.wrap(wavData).order(ByteOrder.LITTLE_ENDIAN)
        buffer.position(22)
        val numChannels = buffer.short.toInt()
        val sampleRate = buffer.int
        buffer.position(34)
        val bitsPerSample = buffer.short.toInt()

        val dataSize = wavData.size - WAV_HEADER_SIZE
        val bytesPerSample = numChannels * bitsPerSample / 8

        return if (bytesPerSample > 0 && sampleRate > 0) {
            (dataSize * 1000L) / (sampleRate * bytesPerSample)
        } else {
            0
        }
    }

    /**
     * 単一テキストを音声合成
     * @param text 合成するテキスト
     * @param speakerName スピーカー名
     * @return 音声データ（WAV形式）
     */
    suspend fun synthesize(text: String, speakerName: String = "ずんだもん"): ByteArray {
        val speakerId = findSpeakerByName(speakerName)?.id ?: DEFAULT_SPEAKER_ID
        val params = EMOTION_PARAMS[Emotion.NEUTRAL]!!
        return synthesizeWithParams(text, params, speakerId)
    }

    private suspend fun synthesizeWithParams(text: String, params: EmotionParams, speakerId: Int): ByteArray {
        try {
            // Step 1: Create audio query
            val queryRequest = Request.Builder()
                .url("$baseUrl/audio_query?text=${java.net.URLEncoder.encode(text, "UTF-8")}&speaker=$speakerId")
                .post("".toRequestBody("application/json".toMediaType()))
                .build()

            val queryResponse = client.newCall(queryRequest).execute()
            if (!queryResponse.isSuccessful) {
                Timber.e("Audio query failed: ${queryResponse.code}")
                throw Exception("音声合成サーバーに接続できませんでした")
            }

            val audioQuery = queryResponse.body?.string()
                ?: throw Exception("音声合成の準備に失敗しました")

            // Apply emotion parameters
            val modifiedQuery = audioQuery
                .replace(Regex(""""speedScale"\s*:\s*[\d.]+"""), """"speedScale": ${params.speedScale}""")
                .replace(Regex(""""pitchScale"\s*:\s*[-\d.]+"""), """"pitchScale": ${params.pitchScale}""")
                .replace(Regex(""""intonationScale"\s*:\s*[\d.]+"""), """"intonationScale": ${params.intonationScale}""")
                .replace(Regex(""""volumeScale"\s*:\s*[\d.]+"""), """"volumeScale": ${params.volumeScale}""")

            // Step 2: Synthesize audio
            val synthesisRequest = Request.Builder()
                .url("$baseUrl/synthesis?speaker=$speakerId")
                .post(modifiedQuery.toRequestBody("application/json".toMediaType()))
                .build()

            val synthesisResponse = client.newCall(synthesisRequest).execute()
            if (!synthesisResponse.isSuccessful) {
                Timber.e("Synthesis failed: ${synthesisResponse.code}")
                throw Exception("音声の合成に失敗しました")
            }

            return synthesisResponse.body?.bytes()
                ?: throw Exception("音声データの取得に失敗しました")
        } catch (e: java.net.UnknownHostException) {
            Timber.e(e, "VOICEVOX server unreachable")
            throw Exception("音声合成サーバーに接続できません。ネットワーク接続を確認してください", e)
        } catch (e: java.net.SocketTimeoutException) {
            Timber.e(e, "VOICEVOX request timeout")
            throw Exception("音声合成がタイムアウトしました。時間をおいて再試行してください", e)
        } catch (e: Exception) {
            if (e.message?.startsWith("音声") == true) {
                throw e // Already user-friendly
            }
            Timber.e(e, "VOICEVOX synthesis error")
            throw Exception("音声の合成に失敗しました", e)
        }
    }

    /**
     * 複数のWAVファイルを結合
     * @param wavChunks WAVファイルのバイト配列リスト
     * @return 結合されたWAVファイル
     */
    private fun combineWavFiles(wavChunks: List<ByteArray>): ByteArray {
        if (wavChunks.size == 1) {
            return wavChunks[0]
        }

        // 全てのオーディオデータを結合
        val audioDataStream = ByteArrayOutputStream()
        wavChunks.forEach { wav ->
            if (wav.size > WAV_HEADER_SIZE) {
                audioDataStream.write(wav, WAV_HEADER_SIZE, wav.size - WAV_HEADER_SIZE)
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
