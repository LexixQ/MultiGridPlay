package dev.lexix.multigridplay.model

enum class AccentTheme(val id: String) {
    NOTHING_RED("nothing_red"),
    MONOCHROME("monochrome"),
    OCEAN_BLUE("ocean_blue"),
    EMERALD("emerald"),
    DYNAMIC("dynamic");

    companion object {
        fun fromId(id: String?): AccentTheme = entries.firstOrNull { it.id == id } ?: NOTHING_RED
    }
}

enum class ScreenOrientationLock(val id: String) {
    AUTO("auto"),
    PORTRAIT("portrait"),
    LANDSCAPE("landscape");

    fun next(): ScreenOrientationLock = when (this) {
        AUTO -> PORTRAIT
        PORTRAIT -> LANDSCAPE
        LANDSCAPE -> AUTO
    }

    companion object {
        fun fromId(id: String?): ScreenOrientationLock = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class TopBarTool(val id: String) {
    MASTER_MUTE("master_mute"),
    MASTER_SEEK("master_seek"),
    SYNC_LOCK("sync_lock"),
    SLEEP_TIMER("sleep_timer"),
    ORIENTATION_LOCK("orientation_lock"),
    BOOKMARKS("bookmarks"),
    COMPARE_WIPE("compare_wipe"),
    FOLDER_FILL("folder_fill"),
    TOUCH_LOCK("touch_lock"),
    BG_AUDIO("bg_audio"),
    EXPORT_MP4("export_mp4"),
    FULLSCREEN("fullscreen");

    companion object {
        val DEFAULT_ORDER: List<TopBarTool> = entries.toList()

        val DEFAULT_PINNED: Set<TopBarTool> = setOf(
            MASTER_MUTE,
            MASTER_SEEK,
            SYNC_LOCK
        )

        fun decodeSet(raw: String?): Set<TopBarTool> {
            if (raw == null) return DEFAULT_PINNED
            if (raw.isBlank()) return emptySet()
            return raw.split(',')
                .mapNotNull { token -> entries.firstOrNull { it.id == token.trim() } }
                .toSet()
        }

        fun encodeSet(tools: Set<TopBarTool>): String = tools.joinToString(",") { it.id }

        fun decodeOrder(raw: String?): List<TopBarTool> {
            if (raw.isNullOrBlank()) return DEFAULT_ORDER
            val seen = LinkedHashSet<TopBarTool>()
            for (token in raw.split(',')) {
                val matched = entries.firstOrNull { it.id == token.trim() }
                if (matched != null) seen.add(matched)
            }
            for (fallback in DEFAULT_ORDER) {
                seen.add(fallback)
            }
            return seen.toList()
        }

        fun encodeOrder(order: List<TopBarTool>): String =
            decodeOrder(order.joinToString(",") { it.id }).joinToString(",") { it.id }
    }
}

/**
 * Immutable user preferences model (#36, #40, #46, #51, #52, reorderable top bar).
 */
data class AppSettings(
    val doubleTapSeekSeconds: Int = DEFAULT_DOUBLE_TAP_SEC,
    val defaultLayoutCount: Int = DEFAULT_LAYOUT_COUNT,
    val defaultLoopEnabled: Boolean = true,
    val subtitleFontFraction: Float = SUBTITLE_NORMAL,
    val accentTheme: AccentTheme = AccentTheme.NOTHING_RED,
    val orientationLock: ScreenOrientationLock = ScreenOrientationLock.AUTO,
    val autoRestoreLastSession: Boolean = true,
    val pauseOnHeadsetDisconnect: Boolean = true,
    val mediaButtonsEnabled: Boolean = true,
    val pinnedTopBarTools: Set<TopBarTool> = TopBarTool.DEFAULT_PINNED,
    val topBarToolOrder: List<TopBarTool> = TopBarTool.DEFAULT_ORDER
) {
    val doubleTapSeekMs: Long
        get() = doubleTapSeekSeconds.coerceIn(3, 30) * 1_000L

    fun defaultLayoutMode(isLandscape: Boolean): LayoutMode = when (defaultLayoutCount) {
        1 -> LayoutMode.SINGLE
        3 -> if (isLandscape) LayoutMode.TRIPLE_HORIZONTAL else LayoutMode.TRIPLE_VERTICAL
        4 -> LayoutMode.QUAD
        6 -> if (isLandscape) LayoutMode.SIX_LANDSCAPE else LayoutMode.SIX_PORTRAIT
        9 -> LayoutMode.NINE
        else -> if (isLandscape) LayoutMode.DUAL_HORIZONTAL else LayoutMode.DUAL_VERTICAL
    }

    fun togglePinnedTool(tool: TopBarTool): AppSettings {
        val next = if (tool in pinnedTopBarTools) pinnedTopBarTools - tool else pinnedTopBarTools + tool
        return copy(pinnedTopBarTools = next)
    }

    fun moveTopBarTool(tool: TopBarTool, delta: Int): AppSettings {
        val normalized = TopBarTool.decodeOrder(TopBarTool.encodeOrder(topBarToolOrder)).toMutableList()
        val index = normalized.indexOf(tool)
        if (index < 0) return this
        val target = (index + delta).coerceIn(0, normalized.lastIndex)
        if (target == index) return this
        normalized.removeAt(index)
        normalized.add(target, tool)
        return copy(topBarToolOrder = normalized.toList())
    }

    fun resetTopBarCustomization(): AppSettings = copy(
        pinnedTopBarTools = TopBarTool.DEFAULT_PINNED,
        topBarToolOrder = TopBarTool.DEFAULT_ORDER
    )

    fun orderedPinnedTools(): List<TopBarTool> =
        TopBarTool.decodeOrder(TopBarTool.encodeOrder(topBarToolOrder)).filter { it in pinnedTopBarTools }

    companion object {
        const val DEFAULT_DOUBLE_TAP_SEC: Int = 5
        const val DEFAULT_LAYOUT_COUNT: Int = 2

        const val SUBTITLE_SMALL: Float = 0.045f
        const val SUBTITLE_NORMAL: Float = 0.060f
        const val SUBTITLE_LARGE: Float = 0.080f
        const val SUBTITLE_XLARGE: Float = 0.100f

        val DOUBLE_TAP_OPTIONS: List<Int> = listOf(5, 10, 15)
        val LAYOUT_COUNT_OPTIONS: List<Int> = listOf(1, 2, 3, 4, 6, 9)
        val SUBTITLE_SIZE_OPTIONS: List<Float> = listOf(SUBTITLE_SMALL, SUBTITLE_NORMAL, SUBTITLE_LARGE, SUBTITLE_XLARGE)
    }
}
