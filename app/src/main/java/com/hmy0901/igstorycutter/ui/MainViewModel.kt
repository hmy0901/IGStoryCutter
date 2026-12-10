package com.hmy0901.igstorycutter.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hmy0901.igstorycutter.BuildConfig
import com.hmy0901.igstorycutter.model.SegmentPlan
import com.hmy0901.igstorycutter.model.SplitProgress
import com.hmy0901.igstorycutter.model.SplitSummary
import com.hmy0901.igstorycutter.model.VideoInfo
import com.hmy0901.igstorycutter.notification.SplitNotificationHelper
import com.hmy0901.igstorycutter.splitter.VideoSplitter
import com.hmy0901.igstorycutter.updater.AppUpdater
import com.hmy0901.igstorycutter.updater.InstallOutcome
import com.hmy0901.igstorycutter.updater.ReleaseInfo
import com.hmy0901.igstorycutter.updater.UpdateCheckResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

data class MainUiState(
    val isAnalyzing: Boolean = false,
    val videoInfo: VideoInfo? = null,
    val maxSegmentSeconds: Float = VideoSplitter.DEFAULT_MAX_SECONDS,
    val overlapSeconds: Float = 0.0f,
    val segmentPlans: List<SegmentPlan> = emptyList(),
    val planError: String? = null,
    val isSplitting: Boolean = false,
    val splitProgress: SplitProgress? = null,
    val splitSummary: SplitSummary? = null,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    // Auto-updater state
    val isCheckingUpdate: Boolean = false,
    val availableRelease: ReleaseInfo? = null,
    val isDownloadingUpdate: Boolean = false,
    val downloadProgress: Float = 0f,
    val pendingInstallApk: File? = null,
    val pendingPermissionIntent: Intent? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        checkForUpdates(manual = false)
    }

    fun loadVideo(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzing = true,
                    videoInfo = null,
                    segmentPlans = emptyList(),
                    planError = null,
                    splitSummary = null,
                    errorMessage = null
                )
            }
            try {
                val info = VideoSplitter.analyzeVideo(getApplication(), uri)
                _uiState.update { state ->
                    state.copy(
                        isAnalyzing = false,
                        videoInfo = info
                    )
                }
                recalculatePlans()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = "讀取影片失敗：${e.message ?: "未知錯誤"}"
                    )
                }
            }
        }
    }

    fun updateMaxSegmentSeconds(seconds: Float) {
        val rounded = ((seconds * 100f).roundToInt() / 100f)
            .coerceIn(VideoSplitter.MIN_MAX_SECONDS, VideoSplitter.MAX_MAX_SECONDS)
        _uiState.update { it.copy(maxSegmentSeconds = rounded, splitSummary = null) }
        recalculatePlans()
    }

    fun updateOverlapSeconds(seconds: Float) {
        val rounded = ((seconds * 100f).roundToInt() / 100f).coerceIn(0f, 5f)
        _uiState.update { it.copy(overlapSeconds = rounded, splitSummary = null) }
        recalculatePlans()
    }

    private fun recalculatePlans() {
        val state = _uiState.value
        val info = state.videoInfo ?: return
        val maxUs = (state.maxSegmentSeconds * 1_000_000.0).roundToInt().toLong()
        val overlapUs = (state.overlapSeconds * 1_000_000.0).roundToInt().toLong()
        try {
            val plans = VideoSplitter.computeSegmentPlans(
                keyframeTimestampsUs = info.keyframeTimestampsUs,
                totalDurationUs = info.durationUs,
                maxSegmentDurationUs = maxUs,
                overlapUs = overlapUs
            )
            _uiState.update { it.copy(segmentPlans = plans, planError = null) }
        } catch (e: Exception) {
            _uiState.update { it.copy(segmentPlans = emptyList(), planError = e.message) }
        }
    }

    fun startSplit() {
        val state = _uiState.value
        val info = state.videoInfo ?: return
        val plans = state.segmentPlans
        if (plans.isEmpty() || state.isSplitting) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSplitting = true,
                    splitProgress = null,
                    splitSummary = null,
                    errorMessage = null
                )
            }
            try {
                val maxDurationMs = (state.maxSegmentSeconds * 1_000.0).roundToInt().toLong()
                val summary = VideoSplitter.splitVideo(
                    context = getApplication(),
                    videoInfo = info,
                    plans = plans,
                    maxDurationMs = maxDurationMs,
                    onProgress = { progress ->
                        _uiState.update { it.copy(splitProgress = progress) }
                    }
                )
                SplitNotificationHelper.showSplitCompleteNotification(getApplication(), summary)
                _uiState.update {
                    it.copy(
                        isSplitting = false,
                        splitSummary = summary
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSplitting = false,
                        errorMessage = "切分失敗：${e.message ?: "未知錯誤"}"
                    )
                }
            }
        }
    }

    fun checkForUpdates(manual: Boolean) {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true) }
            when (val result = AppUpdater.checkForUpdate(BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableRelease = result.release
                        )
                    }
                }
                UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            snackbarMessage = if (manual) "目前已是最新版本 (v${BuildConfig.VERSION_NAME})" else null
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            snackbarMessage = if (manual) "檢查更新失敗：${result.message}" else null
                        )
                    }
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        if (_uiState.value.isDownloadingUpdate) return
        _uiState.update {
            it.copy(
                availableRelease = null,
                downloadProgress = 0f,
                pendingInstallApk = null
            )
        }
    }

    fun startUpdateDownload() {
        val release = _uiState.value.availableRelease ?: return
        if (_uiState.value.isDownloadingUpdate) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloadingUpdate = true,
                    downloadProgress = 0f
                )
            }
            try {
                val apkFile = AppUpdater.downloadApk(
                    context = getApplication(),
                    release = release,
                    onProgress = { progress ->
                        _uiState.update { it.copy(downloadProgress = progress) }
                    }
                )
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        pendingInstallApk = apkFile
                    )
                }
                triggerApkInstall(apkFile)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        snackbarMessage = "下載更新失敗：${e.message ?: "未知錯誤"}"
                    )
                }
            }
        }
    }

    fun triggerApkInstall(apkFile: File) {
        when (val outcome = AppUpdater.installApk(getApplication(), apkFile)) {
            InstallOutcome.Launched -> {
                _uiState.update { it.copy(pendingPermissionIntent = null) }
            }
            is InstallOutcome.NeedsInstallPermission -> {
                _uiState.update {
                    it.copy(pendingPermissionIntent = outcome.settingsIntent)
                }
            }
        }
    }

    fun retryPendingInstallAfterPermission() {
        val apk = _uiState.value.pendingInstallApk ?: return
        _uiState.update { it.copy(pendingPermissionIntent = null) }
        triggerApkInstall(apk)
    }

    fun clearPermissionPrompt() {
        _uiState.update { it.copy(pendingPermissionIntent = null) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }
}
