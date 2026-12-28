package com.mytube.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mytube.app.data.model.CompressionQuality
import com.mytube.app.data.model.CompressionResult
import com.mytube.app.data.model.CompressionUiState
import com.mytube.app.data.model.MediaType
import com.mytube.app.ui.theme.DangerRed
import com.mytube.app.ui.theme.YouTubeBorder
import com.mytube.app.ui.theme.YouTubeRed
import com.mytube.app.ui.theme.YouTubeSurfaceElevated
import com.mytube.app.ui.theme.YouTubeSurfaceVariant
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary
import com.mytube.app.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressionSheet(
    state: CompressionUiState,
    defaultFolderLabel: String,
    onSelectQuality: (CompressionQuality) -> Unit,
    onPickOutputFolder: () -> Unit,
    onClearOutputFolder: () -> Unit,
    onStartCompression: () -> Unit,
    onCancelCompression: () -> Unit,
    onPreviewResult: (CompressionResult) -> Unit,
    onDismiss: () -> Unit
) {
    val target = state.target ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { if (!state.isRunning) onDismiss() },
        sheetState = sheetState,
        containerColor = YouTubeSurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Compress,
                    contentDescription = null,
                    tint = YouTubeRed,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (target.mediaType == MediaType.VIDEO) "Compress Video" else "Compress Audio",
                    style = MaterialTheme.typography.titleLarge,
                    color = YouTubeTextPrimary
                )
            }

            // Original file summary card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(YouTubeSurfaceVariant)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = target.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = YouTubeTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Original: ${target.formattedSize} • ${target.formattedDuration} • ${target.mimeType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = YouTubeTextSecondary
                )
                Text(
                    text = "Original file will never be overwritten or deleted.",
                    style = MaterialTheme.typography.labelSmall,
                    color = YouTubeTextSecondary.copy(alpha = 0.8f)
                )
            }

            when {
                state.result != null -> {
                    CompressionResultCard(
                        result = state.result,
                        onPreview = { onPreviewResult(state.result) },
                        onClose = onDismiss
                    )
                }

                state.isRunning -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(YouTubeSurfaceVariant)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = state.statusText.ifBlank { "Compressing..." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = YouTubeTextPrimary
                            )
                            Text(
                                text = "${(state.progressFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = YouTubeRed
                            )
                        }
                        LinearProgressIndicator(
                            progress = { state.progressFraction.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = YouTubeRed,
                            trackColor = Color.White.copy(alpha = 0.16f)
                        )
                        Text(
                            text = "Running on-device using native MediaCodec. Keep the app open for faster completion.",
                            style = MaterialTheme.typography.labelSmall,
                            color = YouTubeTextSecondary
                        )
                        OutlinedButton(
                            onClick = onCancelCompression,
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, YouTubeBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = YouTubeTextPrimary)
                        ) {
                            Text("Cancel")
                        }
                    }
                }

                else -> {
                    Text(
                        text = "Compression Preset",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = YouTubeTextPrimary
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompressionQuality.entries.forEach { preset ->
                            val selected = preset == state.selectedQuality
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectQuality(preset) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) YouTubeRed.copy(alpha = 0.12f) else YouTubeSurfaceVariant,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) YouTubeRed else YouTubeBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (selected) {
                                            Icons.Rounded.RadioButtonChecked
                                        } else {
                                            Icons.Rounded.RadioButtonUnchecked
                                        },
                                        contentDescription = null,
                                        tint = if (selected) YouTubeRed else YouTubeTextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = preset.displayName,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = YouTubeTextPrimary
                                        )
                                        Text(
                                            text = preset.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = YouTubeTextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Output location selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(YouTubeSurfaceVariant)
                            .clickable(onClick = onPickOutputFolder)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = YouTubeTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Output Folder",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = YouTubeTextPrimary
                                )
                                Text(
                                    text = state.customOutputFolderLabel ?: defaultFolderLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = YouTubeTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (state.customOutputTreeUri != null) {
                            TextButton(onClick = onClearOutputFolder) {
                                Text("Reset", color = YouTubeTextSecondary)
                            }
                        } else {
                            Text(
                                text = "Change",
                                color = YouTubeRed,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    if (state.errorMessage != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(DangerRed.copy(alpha = 0.14f))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = DangerRed,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = DangerRed
                            )
                        }
                    }

                    Button(
                        onClick = onStartCompression,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = YouTubeRed,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = if (state.selectedQuality.isLossless) "Start Lossless Remux" else "Start Compression",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompressionResultCard(
    result: CompressionResult,
    onPreview: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(YouTubeSurfaceVariant)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = Color(0xFF4ADE80),
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Saved Separately",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = YouTubeTextPrimary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Original", style = MaterialTheme.typography.labelSmall, color = YouTubeTextSecondary)
                Text(
                    text = FormatUtils.formatFileSizeMb(result.originalSizeBytes),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = YouTubeTextPrimary
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Result", style = MaterialTheme.typography.labelSmall, color = YouTubeTextSecondary)
                Text(
                    text = FormatUtils.formatCompressionSavings(result.originalSizeBytes, result.compressedSizeBytes),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF4ADE80)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Output", style = MaterialTheme.typography.labelSmall, color = YouTubeTextSecondary)
                Text(
                    text = FormatUtils.formatFileSizeMb(result.compressedSizeBytes),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = YouTubeTextPrimary
                )
            }
        }

        Text(
            text = "${result.outputFolderLabel}/${result.outputFileName}",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = YouTubeTextSecondary
        )
        if (!result.note.isNullOrBlank()) {
            Text(
                text = result.note,
                style = MaterialTheme.typography.labelSmall,
                color = YouTubeTextSecondary.copy(alpha = 0.85f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onPreview,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = YouTubeRed, contentColor = Color.White)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Preview")
            }
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, YouTubeBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = YouTubeTextPrimary)
            ) {
                Text("Done")
            }
        }
    }
}
