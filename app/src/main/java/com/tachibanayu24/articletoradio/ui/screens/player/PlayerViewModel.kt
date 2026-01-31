package com.tachibanayu24.articletoradio.ui.screens.player

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.tachibanayu24.articletoradio.data.entity.Article
import com.tachibanayu24.articletoradio.data.getPlaybackSpeed
import com.tachibanayu24.articletoradio.data.repository.ArticleRepository
import com.tachibanayu24.articletoradio.data.savePlaybackSpeed
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class EmotionSegment(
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
    val emotionSegments: List<EmotionSegment> = emptyList()
)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val articleRepository: ArticleRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var exoPlayer: ExoPlayer? = null
    private var currentArticleId: Long = 0

    fun loadArticle(articleId: Long) {
        currentArticleId = articleId
        viewModelScope.launch {
            val article = articleRepository.getArticleById(articleId).first()
            val savedSpeed = context.getPlaybackSpeed()
            val segments = parseEmotionTimeline(article?.emotionTimeline)
            _uiState.value = _uiState.value.copy(
                article = article,
                playbackSpeed = savedSpeed,
                emotionSegments = segments
            )
            article?.audioFilePath?.let { path ->
                initializePlayer(path, article.playbackPosition, savedSpeed)
            }
        }
    }

    private fun parseEmotionTimeline(json: String?): List<EmotionSegment> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val segments = mutableListOf<EmotionSegment>()
            // シンプルなJSON解析（[{...},{...}]形式）
            val pattern = Regex("""\{"emotion":"(\w+)","startMs":(\d+),"endMs":(\d+)\}""")
            pattern.findAll(json).forEach { match ->
                segments.add(EmotionSegment(
                    emotion = match.groupValues[1],
                    startMs = match.groupValues[2].toLong(),
                    endMs = match.groupValues[3].toLong()
                ))
            }
            segments
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun initializePlayer(audioPath: String, savedPosition: Long, speed: Float) {
        if (exoPlayer != null) return

        exoPlayer = ExoPlayer.Builder(context).build().apply {
            val file = File(audioPath)
            if (file.exists()) {
                setMediaItem(MediaItem.fromUri(file.toURI().toString()))
                prepare()

                // 保存された再生位置から再開
                if (savedPosition > 0) {
                    seekTo(savedPosition)
                }

                // 再生速度を設定
                setPlaybackSpeed(speed)

                // 再生完了時のリスナー
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) {
                            markAsListened()
                        }
                    }
                })
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer?.setPlaybackSpeed(speed)
        _uiState.value = _uiState.value.copy(playbackSpeed = speed)
        viewModelScope.launch {
            context.savePlaybackSpeed(speed)
        }
    }

    fun playPause() {
        exoPlayer?.let { player ->
            if (player.isPlaying) {
                player.pause()
                savePlaybackPosition()
                _uiState.value = _uiState.value.copy(isPlaying = false)
            } else {
                player.play()
                _uiState.value = _uiState.value.copy(isPlaying = true)
            }
        }
    }

    fun seekTo(position: Long) {
        exoPlayer?.seekTo(position)
    }

    fun updatePosition() {
        exoPlayer?.let { player ->
            val position = player.currentPosition
            val duration = player.duration.coerceAtLeast(0)
            val currentEmotion = getCurrentEmotion(position)
            _uiState.value = _uiState.value.copy(
                currentPosition = position,
                duration = duration,
                isPlaying = player.isPlaying,
                currentEmotion = currentEmotion
            )
        }
    }

    private fun getCurrentEmotion(positionMs: Long): String {
        val segments = _uiState.value.emotionSegments
        if (segments.isEmpty()) return "NEUTRAL"

        // 現在位置に該当するセグメントを探す
        val segment = segments.find { positionMs >= it.startMs && positionMs < it.endMs }
        return segment?.emotion ?: segments.lastOrNull()?.emotion ?: "NEUTRAL"
    }

    private fun savePlaybackPosition() {
        val position = exoPlayer?.currentPosition ?: return
        val duration = exoPlayer?.duration?.coerceAtLeast(0) ?: return

        viewModelScope.launch {
            articleRepository.updatePlaybackState(currentArticleId, position, duration)
        }
    }

    private fun markAsListened() {
        viewModelScope.launch {
            // 再生位置を最後に設定してから聴き終わりマーク
            val duration = exoPlayer?.duration?.coerceAtLeast(0) ?: 0
            articleRepository.updatePlaybackState(currentArticleId, duration, duration)
            articleRepository.markAsListened(currentArticleId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        // 画面を離れる時に再生位置を保存
        savePlaybackPosition()
        exoPlayer?.release()
        exoPlayer = null
    }
}
