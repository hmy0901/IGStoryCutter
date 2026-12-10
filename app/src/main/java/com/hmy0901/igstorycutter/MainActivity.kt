package com.hmy0901.igstorycutter

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hmy0901.igstorycutter.ui.MainScreen
import com.hmy0901.igstorycutter.ui.MainViewModel
import com.hmy0901.igstorycutter.ui.theme.IGStoryCutterTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val pickVideoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.loadVideo(uri)
        }
    }

    private val legacyStoragePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allGranted = grants.values.all { it }
        if (!allGranted) {
            viewModel.showSnackbar("需要儲存空間權限才能讀取或寫入相簿影片")
        }
    }

    private val installPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.retryPendingInstallAfterPermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ensureLegacyPermissionsIfNeeded()
        handleIncomingShareIntent(intent)

        setContent {
            IGStoryCutterTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                MainScreen(
                    uiState = uiState,
                    onPickVideo = { pickVideoLauncher.launch("video/*") },
                    onMaxSecondsChange = viewModel::updateMaxSegmentSeconds,
                    onStartSplit = viewModel::startSplit,
                    onOpenInstagram = ::openInstagramApp,
                    onCheckUpdate = { viewModel.checkForUpdates(manual = true) },
                    onDismissUpdate = viewModel::dismissUpdateDialog,
                    onDownloadUpdate = viewModel::startUpdateDownload,
                    onGrantInstallPermission = {
                        uiState.pendingPermissionIntent?.let { settingsIntent ->
                            installPermissionLauncher.launch(settingsIntent)
                        }
                    },
                    onDismissInstallPermission = viewModel::clearPermissionPrompt,
                    onSnackbarShown = viewModel::clearSnackbar
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("video/") == true) {
            val sharedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (sharedUri != null) {
                viewModel.loadVideo(sharedUri)
            }
        }
    }

    private fun openInstagramApp() {
        val launchIntent = packageManager.getLaunchIntentForPackage("com.instagram.android")
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
        } else {
            viewModel.showSnackbar("未偵測到已安裝的 Instagram App")
        }
    }

    private fun ensureLegacyPermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val needed = listOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ).filter {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }
            if (needed.isNotEmpty()) {
                legacyStoragePermissionLauncher.launch(needed.toTypedArray())
            }
        }
    }
}
