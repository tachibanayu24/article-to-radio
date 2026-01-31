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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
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

    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            viewModel.updateUrl(sharedUrl)
            showAddSheet = true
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
                title = { Text("Article to Radio") },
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
                    ArticleCard(
                        article = article,
                        onClick = {
                            if (article.status == ProcessingStatus.COMPLETED) {
                                onNavigateToPlayer(article.id)
                            }
                        },
                        onDelete = { articleToDelete = article }
                    )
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
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val characterImage = remember(article.characterId) {
        CharacterUtil.loadCharacterImage(context, article.characterId, "neutral")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = article.status == ProcessingStatus.COMPLETED) { onClick() }
    ) {
        Box {
            // 背景キャラクター画像（上部をクロップして顔を表示）
            characterImage?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .height(120.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 20.dp, y = (-20).dp)
                        .alpha(0.15f),
                    contentScale = ContentScale.FillHeight,
                    alignment = Alignment.TopCenter
                )
            }

            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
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
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (article.summary != null) {
                            Text(
                                text = article.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row {
                            if (article.publishedAt != null) {
                                Text(
                                    text = "公開: ${article.publishedAt}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = " / ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "生成: ${formatDate(article.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (article.estimatedCostUsd != null) {
                                Text(
                                    text = " / ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "$${String.format("%.4f", article.estimatedCostUsd)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "削除",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    if (article.status == ProcessingStatus.COMPLETED) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = "再生",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // 再生進捗バー（部分的に聴いた場合のみ表示）
                if (article.status == ProcessingStatus.COMPLETED && article.playbackProgress > 0f) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { article.playbackProgress },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (article.isListened) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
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
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.TopCenter
                    )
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
