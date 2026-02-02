package com.tachibanayu24.articletoradio.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tachibanayu24.articletoradio.data.entity.ProcessingStatus

/**
 * 処理ステータスを表示するアイコンコンポーネント
 *
 * @param status 処理ステータス
 * @param isListened 聴き終わったかどうか（COMPLETEDステータス時の色分けに使用）
 * @param showDetails 詳細表示モード（処理中のラベルを表示する）
 * @param modifier Modifier
 */
@Composable
fun ProcessingStatusIcon(
    status: ProcessingStatus,
    isListened: Boolean = false,
    showDetails: Boolean = false,
    modifier: Modifier = Modifier
) {
    when (status) {
        ProcessingStatus.PENDING -> Icon(
            Icons.Default.HourglassEmpty,
            contentDescription = "待機中",
            tint = MaterialTheme.colorScheme.outline,
            modifier = modifier
        )
        ProcessingStatus.FETCHING_ARTICLE -> {
            if (showDetails) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                    Text("取得中", style = MaterialTheme.typography.labelSmall)
                }
            } else {
                Icon(
                    Icons.Default.Sync,
                    contentDescription = "取得中",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = modifier
                )
            }
        }
        ProcessingStatus.GENERATING_SCRIPT -> {
            if (showDetails) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                    Text("生成中", style = MaterialTheme.typography.labelSmall)
                }
            } else {
                Icon(
                    Icons.Default.Sync,
                    contentDescription = "生成中",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = modifier
                )
            }
        }
        ProcessingStatus.SYNTHESIZING_AUDIO -> {
            if (showDetails) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                    Text("合成中", style = MaterialTheme.typography.labelSmall)
                }
            } else {
                Icon(
                    Icons.Default.Sync,
                    contentDescription = "合成中",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = modifier
                )
            }
        }
        ProcessingStatus.COMPLETED -> Icon(
            Icons.Default.CheckCircle,
            contentDescription = if (isListened) "聴き終わり" else "完了",
            tint = if (isListened) {
                MaterialTheme.colorScheme.outline
            } else {
                MaterialTheme.colorScheme.primary
            },
            modifier = modifier
        )
        ProcessingStatus.FAILED -> Icon(
            Icons.Default.Error,
            contentDescription = "失敗",
            tint = MaterialTheme.colorScheme.error,
            modifier = modifier
        )
    }
}
