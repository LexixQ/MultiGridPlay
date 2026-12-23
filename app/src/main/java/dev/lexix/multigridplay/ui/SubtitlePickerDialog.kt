package dev.lexix.multigridplay.ui

import android.content.Context
import androidx.appcompat.app.AlertDialog
import androidx.media3.common.util.UnstableApi
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.model.SlotState
import dev.lexix.multigridplay.player.SlotPlayerHost

/**
 * Per-slot subtitle selection dialog supporting embedded container tracks
 * and external SAF subtitle files (.srt, .ass, .ssa, .vtt, .ttml).
 */
@UnstableApi
object SubtitlePickerDialog {

    fun show(
        context: Context,
        slotIndex: Int,
        slot: SlotState,
        host: SlotPlayerHost,
        onSubtitlesEnabledChanged: (Boolean) -> Unit,
        onPickExternalSubtitle: () -> Unit
    ) {
        val tracks = host.getAvailableSubtitleTracks()
        val labels = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()

        val offLabel = if (!slot.subtitlesEnabled) {
            "✓ ${context.getString(R.string.subtitles_off)}"
        } else {
            context.getString(R.string.subtitles_off)
        }
        labels.add(offLabel)
        actions.add {
            host.disableSubtitles()
            onSubtitlesEnabledChanged(false)
        }

        tracks.forEach { track ->
            val prefix = if (slot.subtitlesEnabled && track.isSelected) "✓ " else ""
            val isExternalMatch = slot.hasExternalSubtitle && track.label == slot.externalSubtitleName
            val text = if (isExternalMatch) {
                "$prefix${context.getString(R.string.subtitles_external_format, track.label)}"
            } else {
                "$prefix${context.getString(R.string.subtitles_embedded_format, track.label)}"
            }
            labels.add(text)
            actions.add {
                host.selectSubtitleTrack(track)
                onSubtitlesEnabledChanged(true)
            }
        }

        labels.add(context.getString(R.string.subtitles_load_external))
        actions.add(onPickExternalSubtitle)

        AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.subtitles_dialog_title, slotIndex + 1))
            .setItems(labels.toTypedArray()) { _, which ->
                actions.getOrNull(which)?.invoke()
            }
            .show()
    }
}
