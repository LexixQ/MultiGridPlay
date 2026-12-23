package dev.lexix.multigridplay.ui

import android.content.Context
import androidx.appcompat.app.AlertDialog
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.model.MultiPlayerState

/**
 * Clean consolidated Tools menu (#40) keeping the top bar streamlined while giving
 * instant labeled access to every mode, dialog, and toggle.
 */
object ToolsDrawerDialog {

    data class Actions(
        val onToggleMasterMute: () -> Unit,
        val onToggleMasterSeek: () -> Unit,
        val onSyncLock: () -> Unit,
        val onOpenSleepTimer: () -> Unit,
        val onCycleOrientationLock: () -> Unit,
        val onToggleCompareWipe: () -> Unit,
        val onFolderFill: () -> Unit,
        val onOpenBookmarks: () -> Unit,
        val onTouchLock: () -> Unit,
        val onToggleBgAudio: () -> Unit,
        val onExportCollage: () -> Unit,
        val onImmersive: () -> Unit,
        val onOpenSettings: () -> Unit,
        val onOpenPrivacy: () -> Unit
    )

    fun show(
        context: Context,
        state: MultiPlayerState,
        sleepTimerStatusLabel: String?,
        orientationStatusLabel: String,
        actions: Actions
    ) {
        val onTag = context.getString(R.string.tool_status_on)
        val offTag = context.getString(R.string.tool_status_off)

        fun labeled(resId: Int, active: Boolean? = null): String {
            val base = context.getString(resId)
            return if (active == null) base else "$base  [${if (active) onTag else offTag}]"
        }

        fun labeledTag(resId: Int, tag: String): String = "${context.getString(resId)}  [$tag]"

        val entries: List<Pair<String, () -> Unit>> = listOf(
            labeled(R.string.tool_name_master_mute, state.isMasterMuted) to actions.onToggleMasterMute,
            labeled(R.string.tool_name_master_seek, state.isMasterSeekVisible) to actions.onToggleMasterSeek,
            labeled(R.string.tool_name_sync_lock, state.syncLock.isLocked) to actions.onSyncLock,
            labeledTag(R.string.tool_name_sleep_timer, sleepTimerStatusLabel ?: offTag) to actions.onOpenSleepTimer,
            labeledTag(R.string.tool_name_orientation_lock, orientationStatusLabel) to actions.onCycleOrientationLock,
            labeled(R.string.tool_name_compare_wipe, state.isCompareWipeMode) to actions.onToggleCompareWipe,
            labeled(R.string.tool_name_folder_fill) to actions.onFolderFill,
            labeled(R.string.tool_name_bookmarks) to actions.onOpenBookmarks,
            labeled(R.string.tool_name_touch_lock, state.isTouchLocked) to actions.onTouchLock,
            labeled(R.string.tool_name_bg_audio, state.isBackgroundAudioEnabled) to actions.onToggleBgAudio,
            labeled(R.string.tool_name_export_mp4) to actions.onExportCollage,
            labeled(R.string.tool_name_fullscreen) to actions.onImmersive,
            context.getString(R.string.settings_title) to actions.onOpenSettings,
            context.getString(R.string.privacy_desc) to actions.onOpenPrivacy
        )

        val labels = entries.map { it.first }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle(R.string.tools_menu_title)
            .setItems(labels) { _, which ->
                entries.getOrNull(which)?.second?.invoke()
            }
            .show()
    }
}
