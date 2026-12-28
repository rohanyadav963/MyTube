package com.mytube.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.mytube.app.ui.state.PendingDeleteItem
import com.mytube.app.ui.theme.DangerRed
import com.mytube.app.ui.theme.YouTubeSurfaceElevated
import com.mytube.app.ui.theme.YouTubeTextPrimary
import com.mytube.app.ui.theme.YouTubeTextSecondary

@Composable
fun DeleteConfirmationDialog(
    item: PendingDeleteItem,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val fileTypeLabel = if (item.isVideo) ".mp4 video" else ".mp3 audio track"
    val artworkLabel = if (item.isVideo) "thumbnail" else "cover art"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YouTubeSurfaceElevated,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DeleteForever,
                contentDescription = null,
                tint = DangerRed
            )
        },
        title = {
            Text(
                text = "Delete permanently?",
                color = YouTubeTextPrimary,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = "This will permanently remove \"${item.title}\" ($fileTypeLabel) and its companion .jpg $artworkLabel from device storage.",
                color = YouTubeTextSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = DangerRed,
                    contentColor = Color.White
                )
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    color = YouTubeTextPrimary
                )
            }
        }
    )
}
