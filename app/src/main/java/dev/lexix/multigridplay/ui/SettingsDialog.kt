package dev.lexix.multigridplay.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.CheckBox
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.model.AccentTheme
import dev.lexix.multigridplay.model.AppSettings
import dev.lexix.multigridplay.model.ScreenOrientationLock
import dev.lexix.multigridplay.model.TopBarTool

/**
 * In-app Settings dialog (#36, #40, #46, #51, #52, #57, reorderable top bar):
 * Accent theme, orientation lock, double-tap seek, startup grid, subtitle font size,
 * session/resume controls, offline backup export/import, and pinned + reorderable top-bar shortcuts.
 */
object SettingsDialog {

    data class Callbacks(
        val onSettingsChanged: (AppSettings) -> Unit,
        val onToggleAutoResume: (Boolean) -> Unit,
        val onClearLastSession: () -> Unit,
        val onClearResumePositions: () -> Unit,
        val onExportBackup: () -> Unit,
        val onImportBackup: () -> Unit
    )

    fun show(
        context: Context,
        settingsProvider: () -> AppSettings,
        resumeEnabledProvider: () -> Boolean,
        callbacks: Callbacks
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
        }

        var dialogRef: AlertDialog? = null

        fun rebuild() {
            root.removeAllViews()
            val s = settingsProvider()

            fun addHeader(titleRes: Int) {
                root.addView(
                    TextView(context).apply {
                        text = context.getString(titleRes)
                        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                        textSize = 13f
                        setTypeface(null, Typeface.BOLD)
                        setPadding(0, dp(12), 0, dp(6))
                    }
                )
            }

            fun addChipRow(chips: List<Triple<String, Boolean, () -> Unit>>) {
                val hScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                chips.forEach { (label, active, onClick) ->
                    val tv = TextView(context).apply {
                        text = label
                        textSize = 11f
                        setTypeface(null, Typeface.BOLD)
                        gravity = Gravity.CENTER
                        setPadding(dp(10), dp(6), dp(10), dp(6))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(6) }
                        ThemeAccentHelper.applyPillState(this, active, s.accentTheme)
                        setOnClickListener {
                            onClick()
                            rebuild()
                        }
                    }
                    row.addView(tv)
                }
                hScroll.addView(row)
                root.addView(hScroll)
            }

            fun addActionButtonsRow(actions: List<Pair<Int, () -> Unit>>) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(4), 0, dp(4))
                }
                actions.forEachIndexed { idx, (labelRes, onClick) ->
                    val btn = TextView(context).apply {
                        text = context.getString(labelRes)
                        textSize = 11f
                        setTypeface(null, Typeface.BOLD)
                        gravity = Gravity.CENTER
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                            .apply { if (idx < actions.lastIndex) marginEnd = dp(6) }
                        ThemeAccentHelper.applyPillState(this, false, s.accentTheme)
                        setOnClickListener { onClick() }
                    }
                    row.addView(btn)
                }
                root.addView(row)
            }

            fun addSwitchRow(labelRes: Int, checked: Boolean, onChanged: (Boolean) -> Unit) {
                root.addView(
                    CheckBox(context).apply {
                        text = context.getString(labelRes)
                        isChecked = checked
                        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                        textSize = 12f
                        setOnCheckedChangeListener { _, isChecked -> onChanged(isChecked) }
                    }
                )
            }

            // 1. Accent Theme
            addHeader(R.string.settings_accent_header)
            val themeLabels = mapOf(
                AccentTheme.NOTHING_RED to R.string.accent_nothing_red,
                AccentTheme.MONOCHROME to R.string.accent_monochrome,
                AccentTheme.OCEAN_BLUE to R.string.accent_ocean_blue,
                AccentTheme.EMERALD to R.string.accent_emerald,
                AccentTheme.DYNAMIC to R.string.accent_dynamic
            )
            addChipRow(
                AccentTheme.entries.map { theme ->
                    Triple(context.getString(themeLabels[theme]!!), s.accentTheme == theme) {
                        callbacks.onSettingsChanged(s.copy(accentTheme = theme))
                    }
                }
            )

            // 2. Screen Orientation Lock (#51)
            addHeader(R.string.settings_orientation_header)
            val orientationLabels = mapOf(
                ScreenOrientationLock.AUTO to R.string.orientation_auto,
                ScreenOrientationLock.PORTRAIT to R.string.orientation_portrait,
                ScreenOrientationLock.LANDSCAPE to R.string.orientation_landscape
            )
            addChipRow(
                ScreenOrientationLock.entries.map { lock ->
                    Triple(context.getString(orientationLabels[lock]!!), s.orientationLock == lock) {
                        callbacks.onSettingsChanged(s.copy(orientationLock = lock))
                    }
                }
            )

            // 3. Double-Tap Seek Duration
            addHeader(R.string.settings_double_tap_header)
            addChipRow(
                AppSettings.DOUBLE_TAP_OPTIONS.map { sec ->
                    Triple("${sec}s", s.doubleTapSeekSeconds == sec) {
                        callbacks.onSettingsChanged(s.copy(doubleTapSeekSeconds = sec))
                    }
                }
            )

            // 4. Startup Default Layout
            addHeader(R.string.settings_default_layout_header)
            addChipRow(
                AppSettings.LAYOUT_COUNT_OPTIONS.map { count ->
                    Triple("$count", s.defaultLayoutCount == count) {
                        callbacks.onSettingsChanged(s.copy(defaultLayoutCount = count))
                    }
                }
            )

            // 5. Subtitle Font Size
            addHeader(R.string.settings_subtitle_size_header)
            val subLabels = listOf(
                AppSettings.SUBTITLE_SMALL to R.string.sub_size_small,
                AppSettings.SUBTITLE_NORMAL to R.string.sub_size_normal,
                AppSettings.SUBTITLE_LARGE to R.string.sub_size_large,
                AppSettings.SUBTITLE_XLARGE to R.string.sub_size_xlarge
            )
            addChipRow(
                subLabels.map { (frac, resId) ->
                    val selected = kotlin.math.abs(s.subtitleFontFraction - frac) < 0.005f
                    Triple(context.getString(resId), selected) {
                        callbacks.onSettingsChanged(s.copy(subtitleFontFraction = frac))
                    }
                }
            )

            // 6. Session & Resume (#52, #28) + Playback Toggles (#36)
            addHeader(R.string.settings_session_header)
            addSwitchRow(R.string.settings_auto_restore_session, s.autoRestoreLastSession) {
                callbacks.onSettingsChanged(settingsProvider().copy(autoRestoreLastSession = it))
            }
            addSwitchRow(R.string.resume_toggle_label, resumeEnabledProvider()) {
                callbacks.onToggleAutoResume(it)
            }
            addActionButtonsRow(
                listOf(
                    R.string.settings_clear_session_btn to { callbacks.onClearLastSession() },
                    R.string.resume_clear_btn to { callbacks.onClearResumePositions() }
                )
            )
            addSwitchRow(R.string.settings_default_loop, s.defaultLoopEnabled) {
                callbacks.onSettingsChanged(settingsProvider().copy(defaultLoopEnabled = it))
            }
            addSwitchRow(R.string.settings_headset_pause, s.pauseOnHeadsetDisconnect) {
                callbacks.onSettingsChanged(settingsProvider().copy(pauseOnHeadsetDisconnect = it))
            }
            addSwitchRow(R.string.settings_media_buttons, s.mediaButtonsEnabled) {
                callbacks.onSettingsChanged(settingsProvider().copy(mediaButtonsEnabled = it))
            }

            // 7. Offline Backup Export / Import (#57)
            addHeader(R.string.settings_backup_header)
            addActionButtonsRow(
                listOf(
                    R.string.backup_export_btn to {
                        dialogRef?.dismiss()
                        callbacks.onExportBackup()
                    },
                    R.string.backup_import_btn to {
                        dialogRef?.dismiss()
                        callbacks.onImportBackup()
                    }
                )
            )

            // 8. Customizable Pinned Top-Bar Shortcuts & Order (#40 + Reorder)
            addHeader(R.string.settings_pinned_tools_header)
            root.addView(
                TextView(context).apply {
                    text = context.getString(R.string.settings_toolbar_order_hint)
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                    textSize = 11f
                    setPadding(0, 0, 0, dp(4))
                }
            )

            val toolNameMap = mapOf(
                TopBarTool.MASTER_MUTE to R.string.tool_name_master_mute,
                TopBarTool.MASTER_SEEK to R.string.tool_name_master_seek,
                TopBarTool.SYNC_LOCK to R.string.tool_name_sync_lock,
                TopBarTool.SLEEP_TIMER to R.string.tool_name_sleep_timer,
                TopBarTool.ORIENTATION_LOCK to R.string.tool_name_orientation_lock,
                TopBarTool.BOOKMARKS to R.string.tool_name_bookmarks,
                TopBarTool.COMPARE_WIPE to R.string.tool_name_compare_wipe,
                TopBarTool.FOLDER_FILL to R.string.tool_name_folder_fill,
                TopBarTool.TOUCH_LOCK to R.string.tool_name_touch_lock,
                TopBarTool.BG_AUDIO to R.string.tool_name_bg_audio,
                TopBarTool.EXPORT_MP4 to R.string.tool_name_export_mp4,
                TopBarTool.FULLSCREEN to R.string.tool_name_fullscreen
            )

            val orderedTools = TopBarTool.decodeOrder(TopBarTool.encodeOrder(s.topBarToolOrder))
            orderedTools.forEachIndexed { idx, tool ->
                val nameRes = toolNameMap[tool] ?: return@forEachIndexed
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(2), 0, dp(2))
                }
                val check = CheckBox(context).apply {
                    text = context.getString(nameRes)
                    isChecked = tool in s.pinnedTopBarTools
                    setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                    textSize = 12f
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnCheckedChangeListener { _, _ ->
                        callbacks.onSettingsChanged(settingsProvider().togglePinnedTool(tool))
                    }
                }
                row.addView(check)

                fun makeArrow(symbolRes: Int, descRes: Int, enabled: Boolean, delta: Int): TextView {
                    return TextView(context).apply {
                        text = context.getString(symbolRes)
                        contentDescription = context.getString(descRes)
                        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                        textSize = 11f
                        gravity = Gravity.CENTER
                        alpha = if (enabled) 1f else 0.3f
                        isEnabled = enabled
                        setBackgroundResource(R.drawable.bg_pill_inactive)
                        setPadding(dp(9), dp(5), dp(9), dp(5))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginStart = dp(4) }
                        if (enabled) {
                            setOnClickListener {
                                callbacks.onSettingsChanged(settingsProvider().moveTopBarTool(tool, delta))
                                rebuild()
                            }
                        }
                    }
                }

                row.addView(makeArrow(R.string.arrow_up_symbol, R.string.move_up_desc, idx > 0, -1))
                row.addView(makeArrow(R.string.arrow_down_symbol, R.string.move_down_desc, idx < orderedTools.lastIndex, +1))
                root.addView(row)
            }

            val resetBtn = TextView(context).apply {
                text = context.getString(R.string.settings_toolbar_reset_btn)
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
                ThemeAccentHelper.applyPillState(this, false, s.accentTheme)
                setOnClickListener {
                    callbacks.onSettingsChanged(settingsProvider().resetTopBarCustomization())
                    rebuild()
                }
            }
            root.addView(resetBtn)
        }

        rebuild()
        val scroll = ScrollView(context).apply { addView(root) }
        dialogRef = AlertDialog.Builder(context)
            .setTitle(R.string.settings_title)
            .setView(scroll)
            .setPositiveButton(R.string.ok, null)
            .show()
    }
}
