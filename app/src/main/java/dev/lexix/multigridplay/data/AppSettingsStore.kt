package dev.lexix.multigridplay.data

import android.content.Context
import dev.lexix.multigridplay.model.AccentTheme
import dev.lexix.multigridplay.model.AppSettings
import dev.lexix.multigridplay.model.ScreenOrientationLock
import dev.lexix.multigridplay.model.TopBarTool

class AppSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val pinnedRaw = if (prefs.contains(KEY_PINNED_TOOLS)) prefs.getString(KEY_PINNED_TOOLS, "") else null
        val orderRaw = prefs.getString(KEY_TOOL_ORDER, null)
        return AppSettings(
            doubleTapSeekSeconds = prefs.getInt(KEY_DOUBLE_TAP_SEC, AppSettings.DEFAULT_DOUBLE_TAP_SEC)
                .takeIf { it in AppSettings.DOUBLE_TAP_OPTIONS } ?: AppSettings.DEFAULT_DOUBLE_TAP_SEC,
            defaultLayoutCount = prefs.getInt(KEY_DEFAULT_LAYOUT, AppSettings.DEFAULT_LAYOUT_COUNT)
                .takeIf { it in AppSettings.LAYOUT_COUNT_OPTIONS } ?: AppSettings.DEFAULT_LAYOUT_COUNT,
            defaultLoopEnabled = prefs.getBoolean(KEY_DEFAULT_LOOP, true),
            subtitleFontFraction = prefs.getFloat(KEY_SUBTITLE_SIZE, AppSettings.SUBTITLE_NORMAL)
                .coerceIn(AppSettings.SUBTITLE_SMALL, AppSettings.SUBTITLE_XLARGE),
            accentTheme = AccentTheme.fromId(prefs.getString(KEY_ACCENT_THEME, null)),
            orientationLock = ScreenOrientationLock.fromId(prefs.getString(KEY_ORIENTATION_LOCK, null)),
            autoRestoreLastSession = prefs.getBoolean(KEY_AUTO_RESTORE_SESSION, true),
            pauseOnHeadsetDisconnect = prefs.getBoolean(KEY_HEADSET_PAUSE, true),
            mediaButtonsEnabled = prefs.getBoolean(KEY_MEDIA_BUTTONS, true),
            pinnedTopBarTools = TopBarTool.decodeSet(pinnedRaw),
            topBarToolOrder = TopBarTool.decodeOrder(orderRaw)
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putInt(KEY_DOUBLE_TAP_SEC, settings.doubleTapSeekSeconds)
            .putInt(KEY_DEFAULT_LAYOUT, settings.defaultLayoutCount)
            .putBoolean(KEY_DEFAULT_LOOP, settings.defaultLoopEnabled)
            .putFloat(KEY_SUBTITLE_SIZE, settings.subtitleFontFraction)
            .putString(KEY_ACCENT_THEME, settings.accentTheme.id)
            .putString(KEY_ORIENTATION_LOCK, settings.orientationLock.id)
            .putBoolean(KEY_AUTO_RESTORE_SESSION, settings.autoRestoreLastSession)
            .putBoolean(KEY_HEADSET_PAUSE, settings.pauseOnHeadsetDisconnect)
            .putBoolean(KEY_MEDIA_BUTTONS, settings.mediaButtonsEnabled)
            .putString(KEY_PINNED_TOOLS, TopBarTool.encodeSet(settings.pinnedTopBarTools))
            .putString(KEY_TOOL_ORDER, TopBarTool.encodeOrder(settings.topBarToolOrder))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "multigridplay_settings"
        private const val KEY_DOUBLE_TAP_SEC = "double_tap_sec"
        private const val KEY_DEFAULT_LAYOUT = "default_layout"
        private const val KEY_DEFAULT_LOOP = "default_loop"
        private const val KEY_SUBTITLE_SIZE = "subtitle_size"
        private const val KEY_ACCENT_THEME = "accent_theme"
        private const val KEY_ORIENTATION_LOCK = "orientation_lock"
        private const val KEY_AUTO_RESTORE_SESSION = "auto_restore_session"
        private const val KEY_HEADSET_PAUSE = "headset_pause"
        private const val KEY_MEDIA_BUTTONS = "media_buttons"
        private const val KEY_PINNED_TOOLS = "pinned_tools"
        private const val KEY_TOOL_ORDER = "tool_order"
    }
}
