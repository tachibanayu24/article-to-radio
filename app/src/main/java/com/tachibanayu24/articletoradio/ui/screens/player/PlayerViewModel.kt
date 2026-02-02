package com.tachibanayu24.articletoradio.ui.screens.player

import android.content.ComponentName
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.tachibanayu24.articletoradio.data.entity.Article
import com.tachibanayu24.articletoradio.data.getPlaybackSpeed
import com.tachibanayu24.articletoradio.data.repository.ArticleRepository
import com.tachibanayu24.articletoradio.data.savePlaybackSpeed
import com.tachibanayu24.articletoradio.service.PlaybackService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import timber.log.Timber
import java.io.File
import javax.inject.Inject

data class EmotionSegment(
    val text: String,
    val emotion: String,
    val startMs: Long,
    val endMs: Long
)

data class PlayerUiState(
    val article: Article? = null,
    val isPlaying: Boolean = false,
    val currentPosition: Long = 0,
    val duration: Long = 0,
    val playbackSpeed: Float = 1.0f,
    val currentEmotion: String = "NEUTRAL",
    val currentSegmentIndex: Int = -1,
    val emotionSegments: List<EmotionSegment> = emptyList(),
    val error: String? = null
)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val articleRepository: ArticleRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var currentArticleId: Long = 0
    private var pendingAudioPath: String? = null
    private var pendingPosition: Long = 0
    private var pendingSpeed: Float = 1.0f

    fun loadArticle(articleId: Long) {
        currentArticleId = articleId
        viewModelScope.launch {
            val article = articleRepository.getArticleById(articleId).first()
            val savedSpeed = context.getPlaybackSpeed()
            val segments = parseEmotionTimeline(article?.emotionTimeline)
            _uiState.value = _uiState.value.copy(
                article = article,
                playbackSpeed = savedSpeed,
                emotionSegments = segments,
                error = null
            )

            if (article == null) {
                Timber.e("Article not found: $articleId")
                _uiState.value = _uiState.value.copy(error = "記事が見つかりません")
                return@launch
            }

            val audioPath = article.audioFilePath
            if (audioPath.isNullOrBlank()) {
                Timber.e("Audio file path is null for article: $articleId")
                _uiState.value = _uiState.value.copy(error = "音声ファイルがありません")
                return@launch
            }

            pendingAudioPath = audioPath
            pendingPosition = article.playbackPosition
            pendingSpeed = savedSpeed
            initializeMediaController()
        }
    }

    private fun initializeMediaController() {
        if (controllerFuture != null) return

        val sessionToken = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java)
        )

        controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture?.addListener({
            mediaController = controllerFuture?.get()
            mediaController?.let { controller ->
                setupPlayer(controller)
            }
        }, MoreExecutors.directExecutor())
    }

    private fun setupPlayer(controller: MediaController) {
        val path = pendingAudioPath ?: return
        val file = File(path)
        if (!file.exists()) {
            Timber.e("Audio file not found: $path")
            _uiState.value = _uiState.value.copy(error = "音声ファイルが見つかりません")
            return
        }

        val article = _uiState.value.article

        // メディアアイテムにメタデータを設定
        val mediaItem = MediaItem.Builder()
            .setUri(file.toURI().toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(article?.title ?: "ボイボ解説")
                    .setArtist(article?.characterId ?: "")
                    .build()
            )
            .build()

        controller.setMediaItem(mediaItem)
        controller.prepare()

        // 保存された再生位置から再開
        if (pendingPosition > 0) {
            controller.seekTo(pendingPosition)
        }

        // 再生速度を設定
        controller.setPlaybackSpeed(pendingSpeed)

        // 自動再生を開始
        controller.play()
        _uiState.value = _uiState.value.copy(isPlaying = true)

        // リスナーを追加
        controller.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    markAsListened()
                }
            }
        })
    }

    private fun parseEmotionTimeline(json: String?): List<EmotionSegment> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val gson = Gson()
            val type = object : TypeToken<List<EmotionSegmentDto>>() {}.type
            val dtos: List<EmotionSegmentDto> = gson.fromJson(json, type)
            dtos.map { dto ->
                EmotionSegment(
                    text = dto.text ?: "",
                    emotion = dto.emotion,
                    startMs = dto.startMs,
                    endMs = dto.endMs
                )
            }
        } catch (e: Exception) {
            Timber.w(e, "Failed to parse emotion timeline with Gson, trying fallback")
            parseEmotionTimelineFallback(json)
        }
    }

    /**
     * Gsonパースに失敗した場合のフォールバック（Regexベース）
     */
    private fun parseEmotionTimelineFallback(json: String): List<EmotionSegment> {
        return try {
            val segments = mutableListOf<EmotionSegment>()
            val pattern = Regex("""\{"text":"((?:[^"\\]|\\.)*)","emotion":"(\w+)","startMs":(\d+),"endMs":(\d+)\}""")
            pattern.findAll(json).forEach { match ->
                val text = match.groupValues[1]
                    .replace("\\n", "\n")
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\")
                segments.add(EmotionSegment(
                    text = text,
                    emotion = match.groupValues[2],
                    startMs = match.groupValues[3].toLong(),
                    endMs = match.groupValues[4].toLong()
                ))
            }
            // 後方互換: textなしの古い形式もサポート
            if (segments.isEmpty()) {
                val oldPattern = Regex("""\{"emotion":"(\w+)","startMs":(\d+),"endMs":(\d+)\}""")
                oldPattern.findAll(json).forEach { match ->
                    segments.add(EmotionSegment(
                        text = "",
                        emotion = match.groupValues[1],
                        startMs = match.groupValues[2].toLong(),
                        endMs = match.groupValues[3].toLong()
                    ))
                }
            }
            segments
        } catch (e: Exception) {
            Timber.e(e, "Failed to parse emotion timeline")
            emptyList()
        }
    }

    // Gson用のデータクラス
    private data class EmotionSegmentDto(
        val text: String?,
        val emotion: String,
        val startMs: Long,
        val endMs: Long
    )

    fun setPlaybackSpeed(speed: Float) {
        mediaController?.setPlaybackSpeed(speed)
        _uiState.value = _uiState.value.copy(playbackSpeed = speed)
        viewModelScope.launch {
            context.savePlaybackSpeed(speed)
        }
    }

    fun playPause() {
        mediaController?.let { controller ->
            if (controller.isPlaying) {
                controller.pause()
                savePlaybackPosition()
                _uiState.value = _uiState.value.copy(isPlaying = false)
            } else {
                controller.play()
                _uiState.value = _uiState.value.copy(isPlaying = true)
            }
        }
    }

    fun seekTo(position: Long) {
        mediaController?.seekTo(position)
    }

    fun seekRelative(deltaMs: Long) {
        mediaController?.let { controller ->
            val newPosition = (controller.currentPosition + deltaMs).coerceIn(0, controller.duration)
            controller.seekTo(newPosition)
        }
    }

    fun updatePosition() {
        mediaController?.let { controller ->
            val position = controller.currentPosition
            val duration = controller.duration.coerceAtLeast(0)
            val (currentEmotion, segmentIndex) = getCurrentEmotionAndIndex(position)
            _uiState.value = _uiState.value.copy(
                currentPosition = position,
                duration = duration,
                isPlaying = controller.isPlaying,
                currentEmotion = currentEmotion,
                currentSegmentIndex = segmentIndex
            )
        }
    }

    private fun getCurrentEmotionAndIndex(positionMs: Long): Pair<String, Int> {
        val segments = _uiState.value.emotionSegments
        if (segments.isEmpty()) return "NEUTRAL" to -1

        val index = segments.indexOfFirst { positionMs >= it.startMs && positionMs < it.endMs }
        return if (index >= 0) {
            segments[index].emotion to index
        } else {
            (segments.lastOrNull()?.emotion ?: "NEUTRAL") to segments.lastIndex
        }
    }

    private fun savePlaybackPosition() {
        val position = mediaController?.currentPosition ?: return
        val duration = mediaController?.duration?.coerceAtLeast(0) ?: return

        viewModelScope.launch {
            articleRepository.updatePlaybackState(currentArticleId, position, duration)
        }
    }

    private fun markAsListened() {
        viewModelScope.launch {
            // 再生位置を最後に設定してから聴き終わりマーク
            val duration = mediaController?.duration?.coerceAtLeast(0) ?: 0
            articleRepository.updatePlaybackState(currentArticleId, duration, duration)
            articleRepository.markAsListened(currentArticleId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        // 画面を離れる時に再生位置を保存
        savePlaybackPosition()
        // コントローラーをリリース（サービスは継続）
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
