package dev.lexix.multigridplay.export

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.VideoCompositorSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import dev.lexix.multigridplay.model.CollageExportLayout
import dev.lexix.multigridplay.model.CollageTilePlacement
import dev.lexix.multigridplay.model.MultiPlayerState
import java.io.File

/**
 * Offline grid MP4 collage exporter (#33) built purely on Jetpack Media3 Transformer
 * and VideoCompositorSettings (zero native FFmpeg bloat, zero broad storage permissions).
 */
@UnstableApi
class CollageExporter(private val context: Context) {

    interface Listener {
        fun onProgress(percent: Int)
        fun onCompleted()
        fun onError(message: String)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTransformer: Transformer? = null
    private var tempOutputFile: File? = null
    private var progressRunnable: Runnable? = null

    fun startExport(
        state: MultiPlayerState,
        isLandscape: Boolean,
        targetUri: Uri,
        listener: Listener
    ) {
        cancel()

        val allPlacements = CollageExportLayout.computePlacements(
            layoutMode = state.layoutMode,
            ratios = state.splitRatios,
            soloSlotIndex = state.soloSlotIndex
        )
        val activePairs = allPlacements.mapNotNull { placement ->
            val slot = state.slots.getOrNull(placement.slotIndex)
            if (slot != null && slot.hasMedia) placement to slot else null
        }
        if (activePairs.isEmpty()) {
            listener.onError("No active videos to export")
            return
        }

        val (outWidth, outHeight) = CollageExportLayout.outputDimensions(state.layoutMode, isLandscape)
        val sequences = mutableListOf<EditedMediaItemSequence>()
        val sequencePlacements = mutableListOf<CollageTilePlacement>()

        for ((placement, slot) in activePairs) {
            val uriStr = slot.uriString ?: continue
            val tileW = makeEven((placement.scaleX * outWidth).toInt().coerceAtLeast(64))
            val tileH = makeEven((placement.scaleY * outHeight).toInt().coerceAtLeast(64))

            val videoEffects = mutableListOf<Effect>()
            val flipX = if (slot.transform.flipHorizontal) -1f else 1f
            val flipY = if (slot.transform.flipVertical) -1f else 1f
            val rotDeg = -slot.transform.rotationDegrees.toFloat()
            if (flipX != 1f || flipY != 1f || rotDeg != 0f) {
                videoEffects.add(
                    ScaleAndRotateTransformation.Builder()
                        .setScale(flipX, flipY)
                        .setRotationDegrees(rotDeg)
                        .build()
                )
            }

            val fitLayout = if (slot.isZoomFill) {
                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            } else {
                Presentation.LAYOUT_SCALE_TO_FIT
            }
            videoEffects.add(Presentation.createForWidthAndHeight(tileW, tileH, fitLayout))

            val removeAudio = state.effectiveVolumeForSlot(slot.index) <= 0f
            val edited = EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(uriStr)))
                .setRemoveAudio(removeAudio)
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            sequences.add(EditedMediaItemSequence.Builder(edited).build())
            sequencePlacements.add(placement)
        }

        if (sequences.isEmpty()) {
            listener.onError("No valid video inputs")
            return
        }

        val compositorSettings = object : VideoCompositorSettings {
            override fun getOutputSize(inputSizes: List<Size>): Size = Size(outWidth, outHeight)

            override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
                val p = sequencePlacements.getOrElse(inputId) { sequencePlacements.first() }
                // Each input is already sized to (tileW, tileH) via Presentation, so OverlayMatrixProvider's
                // built-in (tileW/outW, tileH/outH) scaling places it directly at 1.0x into its cell.
                return OverlaySettings.Builder()
                    .setOverlayFrameAnchor(0f, 0f)
                    .setBackgroundFrameAnchor(p.backgroundAnchorX, p.backgroundAnchorY)
                    .setScale(1f, 1f)
                    .build()
            }
        }

        val composition = Composition.Builder(sequences)
            .setVideoCompositorSettings(compositorSettings)
            .build()

        val tempFile = File(context.cacheDir, "mgp_collage_${System.currentTimeMillis()}.mp4")
        tempOutputFile = tempFile

        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopProgressPolling()
                    copyTempToSafUri(tempFile, targetUri, listener)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    stopProgressPolling()
                    cleanupTempFile()
                    val detail = exportException.localizedMessage ?: exportException.errorCodeName
                    listener.onError(detail)
                }
            })
            .build()

        activeTransformer = transformer
        try {
            transformer.start(composition, tempFile.absolutePath)
            startProgressPolling(transformer, listener)
        } catch (e: Exception) {
            cleanupTempFile()
            listener.onError(e.localizedMessage ?: "Export failed to start")
        }
    }

    fun cancel() {
        stopProgressPolling()
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
        cleanupTempFile()
    }

    private fun startProgressPolling(transformer: Transformer, listener: Listener) {
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                if (activeTransformer !== transformer) return
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    listener.onProgress(holder.progress.coerceIn(0, 100))
                }
                mainHandler.postDelayed(this, PROGRESS_POLL_MS)
            }
        }
        progressRunnable = runnable
        mainHandler.postDelayed(runnable, PROGRESS_POLL_MS)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun copyTempToSafUri(tempFile: File, targetUri: Uri, listener: Listener) {
        Thread {
            try {
                val outStream = context.contentResolver.openOutputStream(targetUri)
                    ?: throw IllegalStateException("Cannot open destination document")
                outStream.use { dst ->
                    tempFile.inputStream().use { src ->
                        src.copyTo(dst)
                    }
                }
                mainHandler.post {
                    activeTransformer = null
                    cleanupTempFile()
                    listener.onCompleted()
                }
            } catch (e: Exception) {
                mainHandler.post {
                    activeTransformer = null
                    cleanupTempFile()
                    listener.onError(e.localizedMessage ?: "Failed to save exported MP4")
                }
            }
        }.start()
    }

    private fun cleanupTempFile() {
        tempOutputFile?.let { runCatching { if (it.exists()) it.delete() } }
        tempOutputFile = null
    }

    private fun makeEven(value: Int): Int = if (value % 2 == 0) value else value + 1

    companion object {
        private const val PROGRESS_POLL_MS: Long = 200L
    }
}
