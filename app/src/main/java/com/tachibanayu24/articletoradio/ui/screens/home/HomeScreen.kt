package com.tachibanayu24.articletoradio.ui.screens.home

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.tachibanayu24.articletoradio.data.entity.Article
import com.tachibanayu24.articletoradio.data.entity.DetailLevel
import com.tachibanayu24.articletoradio.data.entity.ProcessingStatus
import com.tachibanayu24.articletoradio.util.CharacterUtil
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    sharedUrl: String? = null,
    onNavigateToHistory: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToPlayer: (Long) -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val pendingCount by viewModel.pendingCount.collectAsState()
    val articles by viewModel.articles.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()
    var articleToDelete by remember { mutableStateOf<Article?>(null) }
    val clipboardManager = LocalClipboardManager.current

    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            viewModel.updateUrl(sharedUrl)
            showAddSheet = true
        }
    }

    // BottomSheetが開いた時にクリップボードからURLをペースト
    LaunchedEffect(showAddSheet) {
        if (showAddSheet && uiState.url.isBlank()) {
            val clipboardText = clipboardManager.getText()?.text
            if (clipboardText != null && clipboardText.startsWith("http")) {
                viewModel.updateUrl(clipboardText)
            }
        }
    }

    LaunchedEffect(uiState.showSuccess) {
        if (uiState.showSuccess) {
            snackbarHostState.showSnackbar("キューに追加しました")
            viewModel.dismissSuccess()
            showAddSheet = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ボイボ解説") },
                actions = {
                    if (pendingCount > 0) {
                        BadgedBox(
                            badge = { Badge { Text(pendingCount.toString()) } },
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = "処理中")
                        }
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "設定")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddSheet = true }) {
                Icon(Icons.Default.Add, contentDescription = "記事を追加")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        if (articles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "まだ記事がありません",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "+ ボタンから記事を追加しよう",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(articles, key = { it.id }) { article ->
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { dismissValue ->
                            if (dismissValue == SwipeToDismissBoxValue.EndToStart) {
                                articleToDelete = article
                            }
                            false // ダイアログで確認するので自動で消さない
                        }
                    )

                    SwipeToDismissBox(
                        state = dismissState,
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.errorContainer)
                                    .padding(horizontal = 20.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "削除",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        },
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = true
                    ) {
                        ArticleCard(
                            article = article,
                            onClick = {
                                if (article.status == ProcessingStatus.COMPLETED) {
                                    onNavigateToPlayer(article.id)
                                }
                            }
                        )
                    }
                }
                item { Spacer(modifier = Modifier.height(80.dp)) } // FAB用のスペース
            }
        }
    }

    // 記事追加用のBottomSheet
    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            sheetState = sheetState
        ) {
            AddArticleSheet(
                uiState = uiState,
                onUrlChange = viewModel::updateUrl,
                onDetailLevelChange = viewModel::updateDetailLevel,
                onCharacterChange = viewModel::updateCharacter,
                onSubmit = viewModel::submitUrl,
                onDismiss = { showAddSheet = false }
            )
        }
    }

    // 削除確認ダイアログ
    articleToDelete?.let { article ->
        AlertDialog(
            onDismissRequest = { articleToDelete = null },
            title = { Text("削除の確認") },
            text = { Text("「${article.title ?: article.url}」を削除しますか？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteArticle(article.id)
                        articleToDelete = null
                    }
                ) {
                    Text("削除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { articleToDelete = null }) {
                    Text("キャンセル")
                }
            }
        )
    }
}

@Composable
private fun ArticleCard(
    article: Article,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val characterImage = remember(article.characterId) {
        CharacterUtil.loadCharacterImage(context, article.characterId, "neutral")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clickable(enabled = article.status == ProcessingStatus.COMPLETED) { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(MaterialTheme.shapes.medium)
        ) {
            // 背景キャラクター画像（バストアップ部分のみ表示、カードサイズに影響せずズーム）
            characterImage?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            scaleX = 2.5f
                            scaleY = 2.5f
                            transformOrigin = TransformOrigin(1f, 0f)
                            translationX = 1000f
                        }
                        .alpha(0.22f),
                    contentScale = ContentScale.FillHeight,
                    alignment = Alignment.TopCenter
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatusIcon(
                        status = article.status,
                        isListened = article.isListened
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = article.title ?: article.url,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (article.summary != null) {
                            Text(
                                text = article.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        // 詳細度 + メタ情報
                        val detailLevelText = when (article.detailLevel) {
                            DetailLevel.BRIEF -> "ざっくり"
                            DetailLevel.MODERATE -> "ほどほど"
                            DetailLevel.DETAILED -> "くわしく"
                        }
                        Text(
                            text = buildString {
                                append(detailLevelText)
                                append("  |  作成 ${formatDate(article.createdAt)}")
                                if (article.publishedAt != null) {
                                    append("  |  公開 ${article.publishedAt}")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        if (article.estimatedCostUsd != null) {
                            Text(
                                text = "API: $${String.format("%.4f", article.estimatedCostUsd)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }

            // 再生進捗バー（カード底辺に配置）
            if (article.status == ProcessingStatus.COMPLETED && article.playbackProgress > 0f) {
                LinearProgressIndicator(
                    progress = { article.playbackProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.BottomCenter),
                    color = if (article.isListened) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                )
            }
        }
    }
}

@Composable
private fun StatusIcon(status: ProcessingStatus, isListened: Boolean) {
    when (status) {
        ProcessingStatus.PENDING -> Icon(
            Icons.Default.HourglassEmpty,
            contentDescription = "待機中",
            tint = MaterialTheme.colorScheme.outline
        )
        ProcessingStatus.FETCHING_ARTICLE -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp
            )
            Text("取得中", style = MaterialTheme.typography.labelSmall)
        }
        ProcessingStatus.GENERATING_SCRIPT -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp
            )
            Text("生成中", style = MaterialTheme.typography.labelSmall)
        }
        ProcessingStatus.SYNTHESIZING_AUDIO -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp
            )
            Text("合成中", style = MaterialTheme.typography.labelSmall)
        }
        ProcessingStatus.COMPLETED -> Icon(
            Icons.Default.CheckCircle,
            contentDescription = if (isListened) "聴き終わり" else "完了",
            tint = if (isListened) {
                MaterialTheme.colorScheme.outline
            } else {
                MaterialTheme.colorScheme.primary
            }
        )
        ProcessingStatus.FAILED -> Icon(
            Icons.Default.Error,
            contentDescription = "失敗",
            tint = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun AddArticleSheet(
    uiState: HomeUiState,
    onUrlChange: (String) -> Unit,
    onDetailLevelChange: (DetailLevel) -> Unit,
    onCharacterChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
    ) {
        Text(
            text = "記事を追加",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = uiState.url,
            onValueChange = onUrlChange,
            label = { Text("URL") },
            placeholder = { Text("https://...") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = uiState.errorMessage != null
        )

        if (uiState.errorMessage != null) {
            Text(
                text = uiState.errorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // キャラクター選択
        Text(
            text = "キャラクター",
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(CharacterUtil.characters) { character ->
                val characterImage = remember(character.id) {
                    CharacterUtil.loadCharacterImage(context, character.id, "neutral")
                }
                CharacterChip(
                    displayName = character.displayName,
                    image = characterImage,
                    selected = uiState.characterId == character.id,
                    onClick = { onCharacterChange(character.id) }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "詳細度",
            style = MaterialTheme.typography.titleSmall
        )

        Column(modifier = Modifier.selectableGroup()) {
            DetailLevelOption(
                label = "ざっくり",
                description = "要点のみ",
                selected = uiState.detailLevel == DetailLevel.BRIEF,
                onClick = { onDetailLevelChange(DetailLevel.BRIEF) }
            )
            DetailLevelOption(
                label = "ほどほど",
                description = "主要な内容",
                selected = uiState.detailLevel == DetailLevel.MODERATE,
                onClick = { onDetailLevelChange(DetailLevel.MODERATE) }
            )
            DetailLevelOption(
                label = "くわしく",
                description = "詳細な解説",
                selected = uiState.detailLevel == DetailLevel.DETAILED,
                onClick = { onDetailLevelChange(DetailLevel.DETAILED) }
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) {
                Text("キャンセル")
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = onSubmit,
                enabled = !uiState.isSubmitting
            ) {
                if (uiState.isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("追加")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun CharacterChip(
    displayName: String,
    image: ImageBitmap?,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                image?.let { bitmap ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(MaterialTheme.shapes.small)
                    ) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            modifier = Modifier
                                .height(80.dp)
                                .offset(y = (-4).dp),
                            contentScale = ContentScale.FillHeight,
                            alignment = Alignment.TopCenter
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(displayName)
            }
        }
    )
}

@Composable
private fun DetailLevelOption(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = null
        )
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatDate(timestamp: Long): String {
    val sdf = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
