package com.hmy0901.igstorycutter.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hmy0901.igstorycutter.BuildConfig
import com.hmy0901.igstorycutter.model.SplitSummary
import com.hmy0901.igstorycutter.model.VideoInfo
import com.hmy0901.igstorycutter.splitter.VideoSplitter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    uiState: MainUiState,
    onPickVideo: () -> Unit,
    onMaxSecondsChange: (Float) -> Unit,
    onOverlapSecondsChange: (Float) -> Unit,
    onStartSplit: () -> Unit,
    onOpenInstagram: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onGrantInstallPermission: () -> Unit,
    onDismissInstallPermission: () -> Unit,
    onSnackbarShown: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onSnackbarShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "IGStoryCutter",
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onCheckUpdate,
                        enabled = !uiState.isCheckingUpdate
                    ) {
                        if (uiState.isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = "檢查更新"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Video Picker Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "選擇來源影片",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        text = "純本機離線處理、100% 關鍵影格無損秒切（不重新編碼）。您也可以直接從系統相簿「分享」影片至此 App。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = onPickVideo,
                        enabled = !uiState.isAnalyzing && !uiState.isSplitting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (uiState.videoInfo == null) "從相簿挑選影片" else "更換其他影片")
                    }
                }
            }

            // Analyzing Indicator
            if (uiState.isAnalyzing) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text(
                            text = "正在掃描影片關鍵影格 (I-frame)...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            // Error Card
            uiState.errorMessage?.let { err ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // 2. Video Info & Cut Settings Card
            uiState.videoInfo?.let { info ->
                VideoPreviewAndSettingsCard(
                    info = info,
                    uiState = uiState,
                    onMaxSecondsChange = onMaxSecondsChange,
                    onOverlapSecondsChange = onOverlapSecondsChange,
                    onStartSplit = onStartSplit
                )
            }

            // 3. Splitting Progress Card
            AnimatedVisibility(visible = uiState.isSplitting && uiState.splitProgress != null) {
                val progress = uiState.splitProgress
                if (progress != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = progress.message,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            val fraction = if (progress.totalSegments > 0) {
                                progress.currentSegment.toFloat() / progress.totalSegments.toFloat()
                            } else 0f
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // 4. Completion Summary Card
            uiState.splitSummary?.let { summary ->
                SplitSummaryCard(
                    summary = summary,
                    onOpenInstagram = onOpenInstagram
                )
            }
        }
    }

    // Auto-update Available Dialog
    uiState.availableRelease?.let { release ->
        AlertDialog(
            onDismissRequest = onDismissUpdate,
            title = {
                Text(text = "發現新版本 ${release.tagName}")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "目前版本：v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    Text(
                        text = release.releaseNotes,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (uiState.isDownloadingUpdate) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { uiState.downloadProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "下載中 ${(uiState.downloadProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onDownloadUpdate,
                    enabled = !uiState.isDownloadingUpdate
                ) {
                    Text(if (uiState.isDownloadingUpdate) "下載中..." else "立即更新")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissUpdate,
                    enabled = !uiState.isDownloadingUpdate
                ) {
                    Text("稍後再說")
                }
            }
        )
    }

    // Unknown Sources Permission Dialog
    if (uiState.pendingPermissionIntent != null) {
        AlertDialog(
            onDismissRequest = onDismissInstallPermission,
            title = { Text("需要安裝權限") },
            text = {
                Text("請在系統設定中允許 IGStoryCutter「安裝未知應用程式」，授權後返回即可自動繼續安裝更新。")
            },
            confirmButton = {
                Button(onClick = onGrantInstallPermission) {
                    Text("前往設定")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissInstallPermission) {
                    Text("取消")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoPreviewAndSettingsCard(
    info: VideoInfo,
    uiState: MainUiState,
    onMaxSecondsChange: (Float) -> Unit,
    onOverlapSecondsChange: (Float) -> Unit,
    onStartSplit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = info.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                InfoMetric("原片總長", formatDurationMs(info.durationMs))
                InfoMetric("解析度", "${info.width}×${info.height}")
                InfoMetric("關鍵影格", "${info.keyframeTimestampsUs.size} 個")
            }

            HorizontalDivider()

            // Max duration slider + fine-tune steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "單段最大上限",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = "預設 59.80 秒以防 IG 進位超標",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { onMaxSecondsChange(uiState.maxSegmentSeconds - 0.10f) },
                        enabled = !uiState.isSplitting && uiState.maxSegmentSeconds > VideoSplitter.MIN_MAX_SECONDS,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "減少 0.1 秒", modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = String.format(Locale.US, "%.2f 秒", uiState.maxSegmentSeconds),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FilledTonalIconButton(
                        onClick = { onMaxSecondsChange(uiState.maxSegmentSeconds + 0.10f) },
                        enabled = !uiState.isSplitting && uiState.maxSegmentSeconds < VideoSplitter.MAX_MAX_SECONDS,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "增加 0.1 秒", modifier = Modifier.size(16.dp))
                    }
                }
            }

            Slider(
                value = uiState.maxSegmentSeconds,
                onValueChange = onMaxSecondsChange,
                valueRange = VideoSplitter.MIN_MAX_SECONDS..VideoSplitter.MAX_MAX_SECONDS,
                enabled = !uiState.isSplitting
            )

            // Quick max-duration preset buttons
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(59.80f to "59.8s", 60.50f to "60.5s", 61.00f to "61.0s").forEach { (preset, label) ->
                    FilterChip(
                        selected = kotlin.math.abs(uiState.maxSegmentSeconds - preset) < 0.01f,
                        onClick = { onMaxSecondsChange(preset) },
                        enabled = !uiState.isSplitting,
                        label = { Text(label) }
                    )
                }
            }

            if (uiState.maxSegmentSeconds > 60.00f) {
                Text(
                    text = "目前設定超過 60 秒，用於抵銷關鍵影格提前切分誤差；若實際輸出大於 60.0 秒，IG 限動將會自動截斷超出部分。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            HorizontalDivider()

            // Overlap buffering option
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "跨段重疊緩衝（Overlap）",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "抵銷 IG 限動切換下一則時播放器約 0.1～0.2 秒的轉場停頓",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        0.0f to "0.0s 關閉",
                        0.2f to "0.2s",
                        0.5f to "0.5s"
                    ).forEach { (preset, label) ->
                        FilterChip(
                            selected = kotlin.math.abs(uiState.overlapSeconds - preset) < 0.01f,
                            onClick = { onOverlapSecondsChange(preset) },
                            enabled = !uiState.isSplitting,
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (uiState.planError != null) {
                Text(
                    text = uiState.planError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else if (uiState.segmentPlans.isNotEmpty()) {
                Text(
                    text = "預計切分段數：${uiState.segmentPlans.size} 段",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    uiState.segmentPlans.forEach { plan ->
                        AssistChip(
                            onClick = {},
                            label = {
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "#%02d  %.2fs",
                                        plan.index,
                                        plan.durationMs / 1000.0
                                    )
                                )
                            }
                        )
                    }
                }
            }

            Button(
                onClick = onStartSplit,
                enabled = !uiState.isSplitting && uiState.segmentPlans.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCut,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("開始無損切分 (${uiState.segmentPlans.size} 段)")
            }
        }
    }
}

@Composable
private fun SplitSummaryCard(
    summary: SplitSummary,
    onOpenInstagram: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "切分完成！已依序寫入相簿",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = summary.folderRelativePath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            summary.segments.forEach { seg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = seg.fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    val statusLabel = if (seg.actualDurationMs < 60_000L) {
                        "(<60s ✓)"
                    } else {
                        "(>60s IG將截斷)"
                    }
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.2f 秒 %s",
                            seg.actualDurationMs / 1000.0,
                            statusLabel
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (seg.actualDurationMs < 60_000L) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            FilledTonalButton(
                onClick = onOpenInstagram,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("開啟 Instagram 上傳限時動態")
            }
        }
    }
}

@Composable
private fun InfoMetric(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = durationMs / 1000.0
    val mins = (totalSeconds / 60).toInt()
    val secs = totalSeconds % 60
    return String.format(Locale.US, "%02d:%05.2f", mins, secs)
}
