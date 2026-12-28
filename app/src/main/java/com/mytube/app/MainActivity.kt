package com.mytube.app

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.mytube.app.media.AudioPlaybackService
import com.mytube.app.ui.MyTubeApp
import com.mytube.app.ui.state.MainTab
import com.mytube.app.ui.theme.MyTubeTheme
import com.mytube.app.util.PermissionUtils
import com.mytube.app.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val runtimePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onResumeCheckPermissionAndRefresh()
    }

    private val compressionFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Continue using temporary permission granted by the picker
            }
            val label = try {
                DocumentsContract.getTreeDocumentId(uri).substringAfterLast(':')
                    .ifBlank { "Selected folder" }
            } catch (_: Exception) {
                "Selected folder"
            }
            viewModel.setCompressionOutputFolder(uri, label)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#FF181818"))
        )

        handleIncomingIntent(intent)

        setContent {
            MyTubeTheme {
                MyTubeApp(
                    viewModel = viewModel,
                    onRequestRuntimePermissions = ::requestRuntimePermissions,
                    onOpenAllFilesSettings = ::openAllFilesAccessSettings,
                    onPickCompressionOutputFolder = { compressionFolderLauncher.launch(null) },
                    onEnterPipMode = ::enterVideoPipMode
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = viewModel.uiState.value
        if (state.activeVideo != null || state.onlineState.activeOnlineStream != null) {
            enterVideoPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        viewModel.setPipMode(isInPictureInPictureMode)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(AudioPlaybackService.EXTRA_OPEN_MUSIC_PLAYER, false) == true) {
            val state = viewModel.uiState.value
            if (state.activeVideo != null || state.onlineState.activeOnlineStream != null) {
                viewModel.expandVideoPlayer()
            } else {
                viewModel.selectTab(MainTab.SYSTEM_AUDIO)
                if (state.audioPlayback.hasActiveTrack) {
                    viewModel.setNowPlayingExpanded(true)
                }
            }
        }
    }

    private fun requestRuntimePermissions() {
        val permissions = PermissionUtils.requiredRuntimeMediaPermissions()
        runtimePermissionsLauncher.launch(permissions)
    }

    private fun openAllFilesAccessSettings() {
        try {
            startActivity(PermissionUtils.createManageAllFilesIntent(this))
        } catch (_: Exception) {
            startActivity(PermissionUtils.createFallbackAllFilesIntent())
        }
    }

    private fun enterVideoPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }
}
