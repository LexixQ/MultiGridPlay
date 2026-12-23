package dev.lexix.multigridplay.model

/**
 * Pure foldable hinge split calculator (#48) aligning Dual split dividers
 * directly onto a foldable device's physical hinge line.
 */
data class HingeSplitRecommendation(
    val layoutMode: LayoutMode,
    val splitRatio: Float
)

object FoldableHingeCalculator {

    fun computeHingeSplit(
        isVerticalHinge: Boolean,
        hingeCenterPx: Int,
        containerSpanPx: Int
    ): HingeSplitRecommendation? {
        if (containerSpanPx <= 0 || hingeCenterPx <= 0 || hingeCenterPx >= containerSpanPx) {
            return null
        }
        val rawRatio = hingeCenterPx.toFloat() / containerSpanPx.toFloat()
        val clamped = rawRatio.coerceIn(SplitRatios.MIN_SPLIT, SplitRatios.MAX_SPLIT)
        val mode = if (isVerticalHinge) LayoutMode.DUAL_HORIZONTAL else LayoutMode.DUAL_VERTICAL
        return HingeSplitRecommendation(layoutMode = mode, splitRatio = clamped)
    }
}

sealed interface ShortcutAction {
    data object PlayPauseAll : ShortcutAction
    data class MasterJump(val deltaMs: Long) : ShortcutAction
    data object ToggleMasterMute : ShortcutAction
    data object ToggleFullscreen : ShortcutAction
    data object ToggleTouchLock : ShortcutAction
    data object ToggleCompareWipe : ShortcutAction
    data object ToggleMasterBar : ShortcutAction
    data object RestartAll : ShortcutAction
    data class StepGlobalSpeed(val direction: Int) : ShortcutAction
    data class SwitchLayoutCount(val count: Int) : ShortcutAction
}

/**
 * Pure hardware keyboard / Android TV D-Pad shortcut mapper (#48).
 * Uses raw Android KeyEvent keyCode integers so it is 100% unit-testable without framework stubs.
 */
object KeyboardShortcutMapper {
    const val KEYCODE_SPACE = 62
    const val KEYCODE_MEDIA_PLAY_PAUSE = 85
    const val KEYCODE_DPAD_LEFT = 21
    const val KEYCODE_DPAD_RIGHT = 22
    const val KEYCODE_M = 41
    const val KEYCODE_F = 34
    const val KEYCODE_L = 40
    const val KEYCODE_C = 31
    const val KEYCODE_S = 47
    const val KEYCODE_R = 46
    const val KEYCODE_LEFT_BRACKET = 71
    const val KEYCODE_RIGHT_BRACKET = 72
    const val KEYCODE_1 = 8
    const val KEYCODE_2 = 9
    const val KEYCODE_3 = 10
    const val KEYCODE_4 = 11
    const val KEYCODE_6 = 13
    const val KEYCODE_9 = 16

    fun mapKey(keyCode: Int, isShiftPressed: Boolean = false): ShortcutAction? {
        val jumpMs = if (isShiftPressed) 10_000L else 5_000L
        return when (keyCode) {
            KEYCODE_SPACE, KEYCODE_MEDIA_PLAY_PAUSE -> ShortcutAction.PlayPauseAll
            KEYCODE_DPAD_LEFT -> ShortcutAction.MasterJump(-jumpMs)
            KEYCODE_DPAD_RIGHT -> ShortcutAction.MasterJump(jumpMs)
            KEYCODE_M -> ShortcutAction.ToggleMasterMute
            KEYCODE_F -> ShortcutAction.ToggleFullscreen
            KEYCODE_L -> ShortcutAction.ToggleTouchLock
            KEYCODE_C -> ShortcutAction.ToggleCompareWipe
            KEYCODE_S -> ShortcutAction.ToggleMasterBar
            KEYCODE_R -> ShortcutAction.RestartAll
            KEYCODE_LEFT_BRACKET -> ShortcutAction.StepGlobalSpeed(-1)
            KEYCODE_RIGHT_BRACKET -> ShortcutAction.StepGlobalSpeed(+1)
            KEYCODE_1 -> ShortcutAction.SwitchLayoutCount(1)
            KEYCODE_2 -> ShortcutAction.SwitchLayoutCount(2)
            KEYCODE_3 -> ShortcutAction.SwitchLayoutCount(3)
            KEYCODE_4 -> ShortcutAction.SwitchLayoutCount(4)
            KEYCODE_6 -> ShortcutAction.SwitchLayoutCount(6)
            KEYCODE_9 -> ShortcutAction.SwitchLayoutCount(9)
            else -> null
        }
    }
}
