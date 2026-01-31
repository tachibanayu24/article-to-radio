package com.tachibanayu24.articletoradio.api

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class Speaker(
    val id: Int,
    val name: String,
    val styleName: String
)

@Singleton
class VoicevoxService @Inject constructor() {

    private var baseUrl: String = "http://localhost:50021"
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
            Speaker(10, "雨晴はう", "ノーマル"),
            Speaker(9, "波音リツ", "ノーマル")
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

    suspend fun synthesize(text: String): ByteArray {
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

        // Step 2: Synthesize audio
        val synthesisRequest = Request.Builder()
            .url("$baseUrl/synthesis?speaker=$selectedSpeakerId")
            .post(audioQuery.toRequestBody("application/json".toMediaType()))
            .build()

        val synthesisResponse = client.newCall(synthesisRequest).execute()
        if (!synthesisResponse.isSuccessful) {
            throw Exception("Failed to synthesize audio: ${synthesisResponse.code}")
        }

        return synthesisResponse.body?.bytes()
            ?: throw Exception("Empty synthesis response")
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
