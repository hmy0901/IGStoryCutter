package com.hmy0901.igstorycutter.splitter

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.hmy0901.igstorycutter.model.SegmentPlan
import com.hmy0901.igstorycutter.model.SplitPhase
import com.hmy0901.igstorycutter.model.SplitProgress
import com.hmy0901.igstorycutter.model.SplitSegmentResult
import com.hmy0901.igstorycutter.model.SplitSummary
import com.hmy0901.igstorycutter.model.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.max

object VideoSplitter {

    const val DEFAULT_MAX_SECONDS = 59.80f
    const val MIN_MAX_SECONDS = 30.00f
    const val MAX_MAX_SECONDS = 61.00f
    private const val DURATION_VERIFY_TOLERANCE_MS = 500L

    /**
     * Pure keyframe-aligned segment planner.
     *
     * Always cuts backward to the nearest sync sample (I-frame) <= currentStartUs + maxSegmentDurationUs.
     * When overlapUs > 0, each subsequent segment starts at (previousEnd - overlapUs) aligned backward
     * to the nearest keyframe, offsetting IG Story transition pauses.
     */
    fun computeSegmentPlans(
        keyframeTimestampsUs: List<Long>,
        totalDurationUs: Long,
        maxSegmentDurationUs: Long,
        overlapUs: Long = 0L
    ): List<SegmentPlan> {
        require(totalDurationUs > 0L) { "影片總長度必須大於 0" }
        require(maxSegmentDurationUs in 1_000_000L..61_000_000L) {
            "單段上限必須介於 1.00 到 61.00 秒之間"
        }
        require(overlapUs >= 0L && overlapUs < maxSegmentDurationUs) {
            "重疊時間必須大於等於 0 且小於單段上限"
        }

        if (totalDurationUs <= maxSegmentDurationUs) {
            return listOf(SegmentPlan(index = 1, startUs = 0L, endUs = totalDurationUs))
        }

        val sortedKeyframes = keyframeTimestampsUs.distinct().sorted()
        val plans = mutableListOf<SegmentPlan>()
        var currentStartUs = 0L
        var index = 1

        while (totalDurationUs - currentStartUs > maxSegmentDurationUs) {
            val cutoffUs = currentStartUs + maxSegmentDurationUs
            val cutKeyframe = sortedKeyframes.lastOrNull { it > currentStartUs && it <= cutoffUs }
                ?: throw IllegalStateException(
                    "影片關鍵影格 (I-frame) 間隔超過 ${String.format(Locale.US, "%.2f", maxSegmentDurationUs / 1_000_000.0)} 秒，無法在無損不重編碼的情況下切出符合上限的片段"
                )
            plans.add(SegmentPlan(index = index++, startUs = currentStartUs, endUs = cutKeyframe))

            currentStartUs = if (overlapUs > 0L) {
                val targetNextStartUs = (cutKeyframe - overlapUs).coerceAtLeast(0L)
                val alignedNextStart = sortedKeyframes.lastOrNull { it <= targetNextStartUs } ?: 0L
                // Guard against sparse keyframes causing zero forward progress
                if (alignedNextStart > currentStartUs) alignedNextStart else cutKeyframe
            } else {
                cutKeyframe
            }
        }

        if (currentStartUs < totalDurationUs) {
            plans.add(SegmentPlan(index = index, startUs = currentStartUs, endUs = totalDurationUs))
        }

        return plans
    }

    suspend fun analyzeVideo(context: Context, uri: Uri): VideoInfo = withContext(Dispatchers.IO) {
        val (displayName, sizeBytes) = queryDisplayNameAndSize(context, uri)

        var durationMs = 0L
        var width = 0
        var height = 0
        var rotation = 0

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
        } finally {
            runCatching { retriever.release() }
        }

        val keyframes = mutableListOf<Long>()
        var hasAudio = false
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            var videoTrack = -1
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoTrack == -1) {
                    videoTrack = i
                } else if (mime.startsWith("audio/")) {
                    hasAudio = true
                }
            }
            require(videoTrack != -1) { "找不到視訊軌道，請確認選擇的是有效的影片檔案" }

            extractor.selectTrack(videoTrack)
            while (true) {
                coroutineContext.ensureActive()
                val sampleTime = extractor.sampleTime
                if (sampleTime < 0L) break
                if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    keyframes.add(sampleTime)
                }
                if (!extractor.advance()) break
            }
        } finally {
            runCatching { extractor.release() }
        }

        require(durationMs > 0L) { "無法讀取影片長度" }

        VideoInfo(
            uri = uri,
            displayName = displayName,
            durationMs = durationMs,
            width = width,
            height = height,
            rotationDegrees = rotation,
            sizeBytes = sizeBytes,
            keyframeTimestampsUs = keyframes,
            hasAudio = hasAudio
        )
    }

    suspend fun splitVideo(
        context: Context,
        videoInfo: VideoInfo,
        plans: List<SegmentPlan>,
        maxDurationMs: Long,
        onProgress: (SplitProgress) -> Unit
    ): SplitSummary = withContext(Dispatchers.IO) {
        require(plans.isNotEmpty()) { "沒有可切分的片段" }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val baseName = sanitizeFileName(videoInfo.displayName.substringBeforeLast('.'))
            .ifBlank { "Story" }
        val folderName = "${baseName}_$timestamp"
        val relativeFolderPath = "${Environment.DIRECTORY_MOVIES}/IGStoryCutter/$folderName"

        val tempDir = File(context.cacheDir, "split_tmp").apply { mkdirs() }
        val baseEpochSeconds = System.currentTimeMillis() / 1000L
        val results = mutableListOf<SplitSegmentResult>()

        onProgress(
            SplitProgress(
                currentSegment = 0,
                totalSegments = plans.size,
                phase = SplitPhase.PREPARING,
                message = "準備無損切分 ${plans.size} 個片段..."
            )
        )

        for ((idx, plan) in plans.withIndex()) {
            coroutineContext.ensureActive()
            val segmentNumber = idx + 1
            val fileName = String.format(Locale.US, "%03d.mp4", segmentNumber)
            val tempFile = File(tempDir, fileName)
            if (tempFile.exists()) tempFile.delete()

            try {
                onProgress(
                    SplitProgress(
                        currentSegment = segmentNumber,
                        totalSegments = plans.size,
                        phase = SplitPhase.SPLITTING,
                        message = "正在無損切分第 $segmentNumber / ${plans.size} 段 ($fileName)..."
                    )
                )

                muxSingleSegment(
                    context = context,
                    sourceUri = videoInfo.uri,
                    plan = plan,
                    rotationDegrees = videoInfo.rotationDegrees,
                    outputFile = tempFile
                )

                onProgress(
                    SplitProgress(
                        currentSegment = segmentNumber,
                        totalSegments = plans.size,
                        phase = SplitPhase.VERIFYING,
                        message = "驗證第 $segmentNumber 段時長..."
                    )
                )

                val actualDurationMs = readDurationMs(tempFile)
                val allowedMaxMs = maxDurationMs + DURATION_VERIFY_TOLERANCE_MS
                check(actualDurationMs in 1L..allowedMaxMs) {
                    "$fileName 實際時長為 ${actualDurationMs}ms，超過容許上限 ${allowedMaxMs}ms"
                }

                onProgress(
                    SplitProgress(
                        currentSegment = segmentNumber,
                        totalSegments = plans.size,
                        phase = SplitPhase.SAVING,
                        message = "寫入相簿 $fileName..."
                    )
                )

                val itemTimeSeconds = baseEpochSeconds + idx
                val savedUri = saveToMediaStore(
                    context = context,
                    sourceFile = tempFile,
                    folderName = folderName,
                    fileName = fileName,
                    timestampSeconds = itemTimeSeconds
                )

                results.add(
                    SplitSegmentResult(
                        index = segmentNumber,
                        fileName = fileName,
                        contentUri = savedUri,
                        actualDurationMs = actualDurationMs,
                        sizeBytes = tempFile.length()
                    )
                )
            } finally {
                if (tempFile.exists()) {
                    tempFile.delete()
                }
            }
        }

        onProgress(
            SplitProgress(
                currentSegment = plans.size,
                totalSegments = plans.size,
                phase = SplitPhase.DONE,
                message = "全部完成！已儲存至 $relativeFolderPath"
            )
        )

        SplitSummary(
            folderRelativePath = relativeFolderPath,
            segments = results
        )
    }

    private fun muxSingleSegment(
        context: Context,
        sourceUri: Uri,
        plan: SegmentPlan,
        rotationDegrees: Int,
        outputFile: File
    ) {
        val videoExtractor = MediaExtractor()
        var audioExtractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            videoExtractor.setDataSource(context, sourceUri, null)
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var videoFormat: MediaFormat? = null
            var audioFormat: MediaFormat? = null

            for (i in 0 until videoExtractor.trackCount) {
                val format = videoExtractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoTrackIndex == -1) {
                    videoTrackIndex = i
                    videoFormat = format
                } else if (mime.startsWith("audio/") && audioTrackIndex == -1) {
                    audioTrackIndex = i
                    audioFormat = format
                }
            }

            require(videoTrackIndex != -1 && videoFormat != null) { "找不到視訊軌道" }

            val videoMaxInput = if (videoFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                videoFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
            } else {
                2 * 1024 * 1024
            }
            val audioMaxInput = if (audioFormat != null && audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
            } else {
                512 * 1024
            }
            val bufferSize = max(2 * 1024 * 1024, max(videoMaxInput, audioMaxInput))
            val buffer = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (rotationDegrees != 0) {
                muxer.setOrientationHint(rotationDegrees)
            }

            val muxerVideoTrack = muxer.addTrack(videoFormat)
            var muxerAudioTrack = -1
            if (audioTrackIndex != -1 && audioFormat != null) {
                muxerAudioTrack = muxer.addTrack(audioFormat)
                audioExtractor = MediaExtractor().apply {
                    setDataSource(context, sourceUri, null)
                    selectTrack(audioTrackIndex)
                }
            }

            muxer.start()
            muxerStarted = true

            // 1. Write video samples strictly within [plan.startUs, plan.endUs)
            videoExtractor.selectTrack(videoTrackIndex)
            videoExtractor.seekTo(plan.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            while (true) {
                val ts = videoExtractor.sampleTime
                if (ts < 0L || ts >= plan.startUs) break
                if (!videoExtractor.advance()) break
            }

            var segmentBaseUs = -1L
            var lastVideoSampleTimeUs = 0L
            while (true) {
                val sampleTime = videoExtractor.sampleTime
                if (sampleTime < 0L || sampleTime >= plan.endUs) break

                if (segmentBaseUs < 0L) {
                    segmentBaseUs = sampleTime
                }
                lastVideoSampleTimeUs = sampleTime

                val sampleSize = videoExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val extractorFlags = videoExtractor.sampleFlags
                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = (sampleTime - segmentBaseUs).coerceAtLeast(0L)
                bufferInfo.flags = if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }

                muxer.writeSampleData(muxerVideoTrack, buffer, bufferInfo)
                if (!videoExtractor.advance()) break
            }

            check(segmentBaseUs >= 0L) { "第 ${plan.index} 段未讀取到任何視訊影格" }

            // 2. Write audio samples aligned from segmentBaseUs through >= video cut timestamp
            if (audioExtractor != null && muxerAudioTrack != -1) {
                val audioEndTargetUs = maxOf(plan.endUs, lastVideoSampleTimeUs)
                audioExtractor.seekTo(segmentBaseUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                while (true) {
                    val sampleTime = audioExtractor.sampleTime
                    if (sampleTime < 0L) break
                    if (sampleTime < segmentBaseUs) {
                        if (!audioExtractor.advance()) break
                        continue
                    }

                    val sampleSize = audioExtractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break

                    val extractorFlags = audioExtractor.sampleFlags
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = (sampleTime - segmentBaseUs).coerceAtLeast(0L)
                    bufferInfo.flags = if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }

                    muxer.writeSampleData(muxerAudioTrack, buffer, bufferInfo)
                    if (sampleTime >= audioEndTargetUs) break
                    if (!audioExtractor.advance()) break
                }
            }
        } finally {
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor?.release() }
            if (muxer != null) {
                if (muxerStarted) {
                    runCatching { muxer.stop() }
                }
                runCatching { muxer.release() }
            }
        }
    }

    private fun readDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun saveToMediaStore(
        context: Context,
        sourceFile: File,
        folderName: String,
        fileName: String,
        timestampSeconds: Long
    ): Uri {
        val resolver = context.contentResolver
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = "${Environment.DIRECTORY_MOVIES}/IGStoryCutter/$folderName"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Video.Media.DATE_ADDED, timestampSeconds)
                put(MediaStore.Video.Media.DATE_MODIFIED, timestampSeconds)
                put(MediaStore.Video.Media.DATE_TAKEN, timestampSeconds * 1000L)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }

            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("無法建立 MediaStore 項目: $fileName")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("無法寫入 MediaStore 輸出串流: $fileName")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                    put(MediaStore.Video.Media.DATE_ADDED, timestampSeconds)
                    put(MediaStore.Video.Media.DATE_MODIFIED, timestampSeconds)
                    put(MediaStore.Video.Media.DATE_TAKEN, timestampSeconds * 1000L)
                }
                resolver.update(uri, publishValues, null, null)
                uri
            } catch (e: Throwable) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            val targetDir = File(moviesDir, "IGStoryCutter/$folderName").apply { mkdirs() }
            val destFile = File(targetDir, fileName)
            sourceFile.copyTo(destFile, overwrite = true)

            val values = ContentValues().apply {
                put(MediaStore.Video.Media.TITLE, fileName.substringBeforeLast('.'))
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                @Suppress("DEPRECATION")
                put(MediaStore.Video.Media.DATA, destFile.absolutePath)
                put(MediaStore.Video.Media.DATE_ADDED, timestampSeconds)
                put(MediaStore.Video.Media.DATE_MODIFIED, timestampSeconds)
                put(MediaStore.Video.Media.DATE_TAKEN, timestampSeconds * 1000L)
            }
            resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: Uri.fromFile(destFile)
        }
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = "video.mp4"
        var size = 0L
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
    }
}
