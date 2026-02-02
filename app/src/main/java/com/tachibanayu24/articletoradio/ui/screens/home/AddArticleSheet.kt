package com.tachibanayu24.articletoradio.ui.screens.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.tachibanayu24.articletoradio.data.entity.DetailLevel
import com.tachibanayu24.articletoradio.util.CharacterUtil

/**
 * 記事追加用ボトムシート
 */
@Composable
fun AddArticleSheet(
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

/**
 * キャラクター選択チップ
 */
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

/**
 * 詳細度選択オプション
 */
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
