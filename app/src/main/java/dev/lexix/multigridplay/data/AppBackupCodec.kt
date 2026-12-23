package dev.lexix.multigridplay.data

import dev.lexix.multigridplay.model.AccentTheme
import dev.lexix.multigridplay.model.AppSettings
import dev.lexix.multigridplay.model.ScreenOrientationLock
import dev.lexix.multigridplay.model.TopBarTool

data class AppBackupBundle(
    val settings: AppSettings,
    val resumeEnabled: Boolean,
    val bookmarks: List<TimelineBookmark>,
    val resumePositions: Map<String, Long>,
    val lastSession: WorkspacePreset?
)

/**
 * Pure zero-dependency offline backup serializer/deserializer (#57).
 * Bundles settings, custom toolbar pin/order, resume positions, timeline bookmarks,
 * and last-session snapshot into a single human-inspectable UTF-8 file.
 */
object AppBackupCodec {
    private const val MAGIC_HEADER = "MGP_BACKUP_V1"
    private const val SECTION_SETTINGS = "[SETTINGS]"
    private const val SECTION_BOOKMARKS = "[BOOKMARKS]"
    private const val SECTION_RESUME = "[RESUME]"
    private const val SECTION_SESSION = "[SESSION]"

    fun encode(bundle: AppBackupBundle): String {
        val s = bundle.settings
        val sb = StringBuilder()
        sb.append(MAGIC_HEADER).append('\n')
        sb.append(SECTION_SETTINGS).append('\n')
        sb.append("double_tap_sec=").append(s.doubleTapSeekSeconds).append('\n')
        sb.append("default_layout=").append(s.defaultLayoutCount).append('\n')
        sb.append("default_loop=").append(s.defaultLoopEnabled).append('\n')
        sb.append("subtitle_size=").append(s.subtitleFontFraction).append('\n')
        sb.append("accent_theme=").append(s.accentTheme.id).append('\n')
        sb.append("orientation_lock=").append(s.orientationLock.id).append('\n')
        sb.append("auto_restore_session=").append(s.autoRestoreLastSession).append('\n')
        sb.append("headset_pause=").append(s.pauseOnHeadsetDisconnect).append('\n')
        sb.append("media_buttons=").append(s.mediaButtonsEnabled).append('\n')
        sb.append("pinned_tools=").append(TopBarTool.encodeSet(s.pinnedTopBarTools)).append('\n')
        sb.append("tool_order=").append(TopBarTool.encodeOrder(s.topBarToolOrder)).append('\n')
        sb.append("resume_enabled=").append(bundle.resumeEnabled).append('\n')

        sb.append(SECTION_BOOKMARKS).append('\n')
        sb.append(BookmarkCodec.encodeList(bundle.bookmarks))

        sb.append(SECTION_RESUME).append('\n')
        sb.append(ResumePositionCodec.encode(bundle.resumePositions))

        sb.append(SECTION_SESSION).append('\n')
        bundle.lastSession?.let { session ->
            sb.append(WorkspacePresetCodec.encodeList(listOf(session)))
        }
        return sb.toString()
    }

    fun decode(raw: String?): AppBackupBundle? {
        if (raw.isNullOrBlank()) return null
        val lines = raw.lineSequence().toList()
        if (lines.firstOrNull()?.trim() != MAGIC_HEADER) return null

        val settingsMap = mutableMapOf<String, String>()
        val bookmarksBuf = StringBuilder()
        val resumeBuf = StringBuilder()
        val sessionBuf = StringBuilder()
        var section = ""

        for (i in 1 until lines.size) {
            val line = lines[i]
            when (line.trim()) {
                SECTION_SETTINGS, SECTION_BOOKMARKS, SECTION_RESUME, SECTION_SESSION -> {
                    section = line.trim()
                    continue
                }
            }
            when (section) {
                SECTION_SETTINGS -> {
                    val eq = line.indexOf('=')
                    if (eq > 0) {
                        settingsMap[line.substring(0, eq).trim()] = line.substring(eq + 1)
                    }
                }
                SECTION_BOOKMARKS -> bookmarksBuf.append(line).append('\n')
                SECTION_RESUME -> resumeBuf.append(line).append('\n')
                SECTION_SESSION -> sessionBuf.append(line).append('\n')
            }
        }

        val defaults = AppSettings()
        val settings = AppSettings(
            doubleTapSeekSeconds = settingsMap["double_tap_sec"]?.toIntOrNull()
                ?.takeIf { it in AppSettings.DOUBLE_TAP_OPTIONS } ?: defaults.doubleTapSeekSeconds,
            defaultLayoutCount = settingsMap["default_layout"]?.toIntOrNull()
                ?.takeIf { it in AppSettings.LAYOUT_COUNT_OPTIONS } ?: defaults.defaultLayoutCount,
            defaultLoopEnabled = settingsMap["default_loop"]?.toBooleanStrictOrNull() ?: defaults.defaultLoopEnabled,
            subtitleFontFraction = settingsMap["subtitle_size"]?.toFloatOrNull()
                ?.coerceIn(AppSettings.SUBTITLE_SMALL, AppSettings.SUBTITLE_XLARGE) ?: defaults.subtitleFontFraction,
            accentTheme = AccentTheme.fromId(settingsMap["accent_theme"]),
            orientationLock = ScreenOrientationLock.fromId(settingsMap["orientation_lock"]),
            autoRestoreLastSession = settingsMap["auto_restore_session"]?.toBooleanStrictOrNull()
                ?: defaults.autoRestoreLastSession,
            pauseOnHeadsetDisconnect = settingsMap["headset_pause"]?.toBooleanStrictOrNull()
                ?: defaults.pauseOnHeadsetDisconnect,
            mediaButtonsEnabled = settingsMap["media_buttons"]?.toBooleanStrictOrNull()
                ?: defaults.mediaButtonsEnabled,
            pinnedTopBarTools = if (settingsMap.containsKey("pinned_tools")) {
                TopBarTool.decodeSet(settingsMap["pinned_tools"])
            } else defaults.pinnedTopBarTools,
            topBarToolOrder = TopBarTool.decodeOrder(settingsMap["tool_order"])
        )

        val resumeEnabled = settingsMap["resume_enabled"]?.toBooleanStrictOrNull() ?: true
        val bookmarks = BookmarkCodec.decodeList(bookmarksBuf.toString())
        val resumePositions = ResumePositionCodec.decode(resumeBuf.toString())
        val lastSession = WorkspacePresetCodec.decodeList(sessionBuf.toString()).firstOrNull()

        return AppBackupBundle(
            settings = settings,
            resumeEnabled = resumeEnabled,
            bookmarks = bookmarks,
            resumePositions = resumePositions,
            lastSession = lastSession
        )
    }
}
