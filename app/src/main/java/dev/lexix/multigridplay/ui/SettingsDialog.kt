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
import dev.lexix.multigridplay.model.TopBarTool

/**
 * In-app Settings dialog (#46, #36, #40):
 * Accent theme, double-tap seek duration, startup grid, subtitle font size,
 * default loop, opt-in headset/media button toggles, and pinned top-bar shortcuts.
 */
object SettingsDialog {

    fun show(
        context: Context,
        settingsProvider: () -> AppSettings,
        onSettingsChanged: (AppSettings) -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
        }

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
                        setPadding(0, dp(10), 0, dp(6))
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
                        onSettingsChanged(s.copy(accentTheme = theme))
                    }
                }
            )

            // 2. Double-Tap Seek Duration
            addHeader(R.string.settings_double_tap_header)
            addChipRow(
                AppSettings.DOUBLE_TAP_OPTIONS.map { sec ->
                    Triple("${sec}s", s.doubleTapSeekSeconds == sec) {
                        onSettingsChanged(s.copy(doubleTapSeekSeconds = sec))
                    }
                }
            )

            // 3. Startup Default Layout
            addHeader(R.string.settings_default_layout_header)
            addChipRow(
                AppSettings.LAYOUT_COUNT_OPTIONS.map { count ->
                    Triple("$count", s.defaultLayoutCount == count) {
                        onSettingsChanged(s.copy(defaultLayoutCount = count))
                    }
                }
            )

            // 4. Subtitle Font Size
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
                        onSettingsChanged(s.copy(subtitleFontFraction = frac))
                    }
                }
            )

            // 5. Playback & Opt-In Headset / Media Button Toggles (#36)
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

            addSwitchRow(R.string.settings_default_loop, s.defaultLoopEnabled) {
                onSettingsChanged(settingsProvider().copy(defaultLoopEnabled = it))
            }
            addSwitchRow(R.string.settings_headset_pause, s.pauseOnHeadsetDisconnect) {
                onSettingsChanged(settingsProvider().copy(pauseOnHeadsetDisconnect = it))
            }
            addSwitchRow(R.string.settings_media_buttons, s.mediaButtonsEnabled) {
                onSettingsChanged(settingsProvider().copy(mediaButtonsEnabled = it))
            }

            // 6. Pinned Top-Bar Shortcuts (#40)
            addHeader(R.string.settings_pinned_tools_header)
            val toolNameMap = mapOf(
                TopBarTool.MASTER_MUTE to R.string.tool_name_master_mute,
                TopBarTool.MASTER_SEEK to R.string.tool_name_master_seek,
                TopBarTool.SYNC_LOCK to R.string.tool_name_sync_lock,
                TopBarTool.PRESETS to R.string.tool_name_presets,
                TopBarTool.BOOKMARKS to R.string.tool_name_bookmarks,
                TopBarTool.COMPARE_WIPE to R.string.tool_name_compare_wipe,
                TopBarTool.FOLDER_FILL to R.string.tool_name_folder_fill,
                TopBarTool.TOUCH_LOCK to R.string.tool_name_touch_lock,
                TopBarTool.BG_AUDIO to R.string.tool_name_bg_audio,
                TopBarTool.EXPORT_MP4 to R.string.tool_name_export_mp4,
                TopBarTool.FULLSCREEN to R.string.tool_name_fullscreen
            )
            TopBarTool.entries.forEach { tool ->
                val nameRes = toolNameMap[tool] ?: return@forEach
                addSwitchRow(nameRes, tool in s.pinnedTopBarTools) {
                    onSettingsChanged(settingsProvider().togglePinnedTool(tool))
                }
            }
        }

        rebuild()
        val scroll = ScrollView(context).apply { addView(root) }
        AlertDialog.Builder(context)
            .setTitle(R.string.settings_title)
            .setView(scroll)
            .setPositiveButton(R.string.ok, null)
            .show()
    }
}
