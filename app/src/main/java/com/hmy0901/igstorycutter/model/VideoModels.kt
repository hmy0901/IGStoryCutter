package com.hmy0901.igstorycutter.model

import android.net.Uri

data class VideoInfo(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val sizeBytes: Long,
    val keyframeTimestampsUs: List<Long>,
    val hasAudio: Boolean
) {
    val durationUs: Long get() = durationMs * 1_000L
}

data class SegmentPlan(
    val index: Int,
    val startUs: Long,
    val endUs: Long
) {
    val durationUs: Long get() = (endUs - startUs).coerceAtLeast(0L)
    val durationMs: Long get() = durationUs / 1_000L
}

data class SplitSegmentResult(
    val index: Int,
    val fileName: String,
    val contentUri: Uri,
    val actualDurationMs: Long,
    val sizeBytes: Long
)

enum class SplitPhase {
    PREPARING,
    SPLITTING,
    VERIFYING,
    SAVING,
    DONE
}

data class SplitProgress(
    val currentSegment: Int,
    val totalSegments: Int,
    val phase: SplitPhase,
    val message: String
)

data class SplitSummary(
    val folderRelativePath: String,
    val segments: List<SplitSegmentResult>
)
