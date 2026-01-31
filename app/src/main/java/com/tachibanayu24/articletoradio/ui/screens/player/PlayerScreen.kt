package com.tachibanayu24.articletoradio.ui.screens.player

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.basicMarquee
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.tachibanayu24.articletoradio.util.CharacterUtil
import kotlin.math.abs
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    articleId: Long,
    onNavigateBack: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var lastUserScrollTime by remember { mutableStateOf(0L) }
    val autoScrollDelayMs = 3000L // ユーザー操作後、3秒後に自動スクロール復帰

    LaunchedEffect(articleId) {
        viewModel.loadArticle(articleId)
    }

    LaunchedEffect(Unit) {
        while (true) {
            viewModel.updatePosition()
            delay(500)
        }
    }

    // ユーザーのスクロールを検知
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .collect { isScrolling ->
                if (isScrolling) {
                    lastUserScrollTime = System.currentTimeMillis()
                }
            }
    }

    // 現在のセグメントに自動スクロール（ユーザー操作後は一定時間待機）
    LaunchedEffect(uiState.currentSegmentIndex, uiState.isPlaying) {
        if (uiState.currentSegmentIndex >= 0 && uiState.isPlaying) {
            val timeSinceUserScroll = System.currentTimeMillis() - lastUserScrollTime
            if (timeSinceUserScroll < autoScrollDelayMs) {
                delay(autoScrollDelayMs - timeSinceUserScroll)
            }
            listState.animateScrollToItem(uiState.currentSegmentIndex)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.article?.title ?: "再生",
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(
                            animationMode = MarqueeAnimationMode.Immediately,
                            velocity = 30.dp
                        )
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    uiState.article?.let { article ->
                        TextButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(article.url))
                                context.startActivity(intent)
                            }
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("元記事", modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            uiState.article?.let { article ->
                // キャラクター画像（現在の感情に応じて変更）
                val characterImage = CharacterUtil.loadCharacterImage(
                    context,
                    article.characterId,
                    uiState.currentEmotion.lowercase()
                )

                // 台本表示エリア（YouTube Music風）+ 背景キャラクター
                if (uiState.emotionSegments.isNotEmpty() && uiState.emotionSegments.any { it.text.isNotBlank() }) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        // 背景キャラクター画像（拡大して下部が見切れる）
                        characterImage?.let { bitmap ->
                            Image(
                                bitmap = bitmap,
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .scale(2.5f)
                                    .align(Alignment.TopCenter)
                                    .offset(y = 100.dp)
                                    .alpha(0.15f),
                                contentScale = ContentScale.Fit
                            )
                        }

                        // 台本
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // 上部のスペース
                            item { Spacer(modifier = Modifier.height(40.dp)) }

                            itemsIndexed(uiState.emotionSegments) { index, segment ->
                                if (segment.text.isNotBlank()) {
                                    LyricStyleSegment(
                                        text = segment.text,
                                        currentIndex = uiState.currentSegmentIndex,
                                        thisIndex = index,
                                        onClick = { viewModel.seekTo(segment.startMs) }
                                    )
                                }
                            }

                            // 下部のスペース
                            item { Spacer(modifier = Modifier.height(40.dp)) }
                        }

                        // 上部のグラデーション
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.surface,
                                            Color.Transparent
                                        )
                                    )
                                )
                        )

                        // 下部のグラデーション
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            MaterialTheme.colorScheme.surface
                                        )
                                    )
                                )
                        )
                    }
                } else {
                    // 台本がない場合はサマリーを表示
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        // 背景キャラクター画像（拡大して下部が見切れる）
                        characterImage?.let { bitmap ->
                            Image(
                                bitmap = bitmap,
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .scale(2.5f)
                                    .align(Alignment.TopCenter)
                                    .offset(y = 100.dp)
                                    .alpha(0.15f),
                                contentScale = ContentScale.Fit
                            )
                        }
                        Text(
                            text = article.summary ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                // 再生コントロール
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // シークバー
                    Slider(
                        value = if (uiState.duration > 0) {
                            uiState.currentPosition.toFloat() / uiState.duration.toFloat()
                        } else 0f,
                        onValueChange = { fraction ->
                            viewModel.seekTo((fraction * uiState.duration).toLong())
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatTime(uiState.currentPosition),
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = formatTime(uiState.duration),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 再生ボタン
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.seekRelative(-5000) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Replay5,
                                contentDescription = "5秒戻る",
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        FilledIconButton(
                            onClick = { viewModel.playPause() },
                            modifier = Modifier.size(64.dp)
                        ) {
                            Icon(
                                imageVector = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (uiState.isPlaying) "一時停止" else "再生",
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        IconButton(
                            onClick = { viewModel.seekRelative(5000) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Forward5,
                                contentDescription = "5秒進む",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 再生速度
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            FilterChip(
                                selected = uiState.playbackSpeed == speed,
                                onClick = { viewModel.setPlaybackSpeed(speed) },
                                label = { Text("${speed}x", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricStyleSegment(
    text: String,
    currentIndex: Int,
    thisIndex: Int,
    onClick: () -> Unit
) {
    val distance = abs(thisIndex - currentIndex)
    val isCurrent = thisIndex == currentIndex
    val isPast = thisIndex < currentIndex

    // 距離に応じた透明度（現在: 1.0、1つ離れる: 0.5、2つ以上: 0.3）
    val targetAlpha = when {
        isCurrent -> 1f
        distance == 1 -> 0.5f
        else -> 0.3f
    }

    // 距離に応じたスケール（現在: 1.0、離れるほど小さく）
    val targetScale = when {
        isCurrent -> 1f
        distance == 1 -> 0.92f
        else -> 0.85f
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 300),
        label = "alpha"
    )

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = 300),
        label = "scale"
    )

    val textColor = when {
        isCurrent -> MaterialTheme.colorScheme.primary
        isPast -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.onSurface
    }

    val fontSize = if (isCurrent) 20.sp else 16.sp

    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge.copy(
            fontSize = fontSize,
            lineHeight = fontSize * 1.5
        ),
        color = textColor,
        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .scale(animatedScale)
            .alpha(animatedAlpha)
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 16.dp)
    )
}

private fun formatTime(milliseconds: Long): String {
    val totalSeconds = milliseconds / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
