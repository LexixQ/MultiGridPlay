package dev.lexix.multigridplay.ui

import android.annotation.SuppressLint
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.databinding.ActivityMainBinding
import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.SplitRatios
import kotlin.math.abs

/**
 * Handles live touch dragging and double-tap resetting for the 4 split divider handles.
 */
object DividerDragController {

    private enum class Axis {
        H_PRIMARY,
        H_SECONDARY,
        V_PRIMARY,
        V_SECONDARY,
        WIPE_COMPARE
    }

    private const val DOUBLE_TAP_RESET_MS: Long = 280L

    fun attach(
        binding: ActivityMainBinding,
        stateProvider: () -> MultiPlayerState,
        onRatiosChanged: (SplitRatios) -> Unit,
        onResetCurrentMode: () -> Unit,
        onWipeFractionChanged: (Float) -> Unit = {}
    ) {
        attachHandle(binding, binding.dividerH1, binding.pillH1, Axis.H_PRIMARY, stateProvider, onRatiosChanged, onResetCurrentMode, onWipeFractionChanged)
        attachHandle(binding, binding.dividerH2, binding.pillH2, Axis.H_SECONDARY, stateProvider, onRatiosChanged, onResetCurrentMode, onWipeFractionChanged)
        attachHandle(binding, binding.dividerV1, binding.pillV1, Axis.V_PRIMARY, stateProvider, onRatiosChanged, onResetCurrentMode, onWipeFractionChanged)
        attachHandle(binding, binding.dividerV2, binding.pillV2, Axis.V_SECONDARY, stateProvider, onRatiosChanged, onResetCurrentMode, onWipeFractionChanged)
        attachHandle(binding, binding.dividerWipe, binding.pillWipe, Axis.WIPE_COMPARE, stateProvider, onRatiosChanged, onResetCurrentMode, onWipeFractionChanged)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachHandle(
        binding: ActivityMainBinding,
        handle: View,
        pill: View,
        axis: Axis,
        stateProvider: () -> MultiPlayerState,
        onRatiosChanged: (SplitRatios) -> Unit,
        onResetCurrentMode: () -> Unit,
        onWipeFractionChanged: (Float) -> Unit
    ) {
        var lastTapMs = 0L
        var moved = false
        var downX = 0f
        var downY = 0f
        val containerLoc = IntArray(2)

        handle.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    moved = false
                    downX = event.rawX
                    downY = event.rawY
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    pill.setBackgroundResource(R.drawable.bg_divider_pill_active)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && (abs(event.rawX - downX) > 6f || abs(event.rawY - downY) > 6f)) {
                        moved = true
                    }
                    binding.slotContainer.getLocationOnScreen(containerLoc)
                    val isHorizontalBar = axis == Axis.H_PRIMARY || axis == Axis.H_SECONDARY
                    val rawRatio = if (isHorizontalBar) {
                        val h = binding.slotContainer.height.coerceAtLeast(1)
                        (event.rawY - containerLoc[1]) / h.toFloat()
                    } else {
                        val w = binding.slotContainer.width.coerceAtLeast(1)
                        (event.rawX - containerLoc[0]) / w.toFloat()
                    }
                    if (axis == Axis.WIPE_COMPARE) {
                        onWipeFractionChanged(rawRatio)
                    } else {
                        val state = stateProvider()
                        val updated = computeUpdatedRatios(state.layoutMode, state.splitRatios, axis, rawRatio)
                        if (updated != state.splitRatios) {
                            onRatiosChanged(updated)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pill.setBackgroundResource(if (axis == Axis.WIPE_COMPARE) R.drawable.bg_divider_pill_active else R.drawable.bg_divider_pill)
                    if (!moved && event.actionMasked == MotionEvent.ACTION_UP) {
                        val now = SystemClock.uptimeMillis()
                        if (now - lastTapMs <= DOUBLE_TAP_RESET_MS) {
                            lastTapMs = 0L
                            if (axis == Axis.WIPE_COMPARE) {
                                onWipeFractionChanged(0.5f)
                            } else {
                                onResetCurrentMode()
                            }
                        } else {
                            lastTapMs = now
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun computeUpdatedRatios(
        layoutMode: LayoutMode,
        current: SplitRatios,
        axis: Axis,
        rawRatio: Float
    ): SplitRatios {
        return when (layoutMode) {
            LayoutMode.DUAL_VERTICAL, LayoutMode.DUAL_HORIZONTAL ->
                current.withDualRatio(rawRatio)
            LayoutMode.TRIPLE_VERTICAL -> when (axis) {
                Axis.H_PRIMARY -> current.withTripleFirstRatio(rawRatio)
                Axis.H_SECONDARY -> current.withTripleSecondRatio(rawRatio)
                else -> current
            }
            LayoutMode.TRIPLE_HORIZONTAL -> when (axis) {
                Axis.V_PRIMARY -> current.withTripleFirstRatio(rawRatio)
                Axis.V_SECONDARY -> current.withTripleSecondRatio(rawRatio)
                else -> current
            }
            LayoutMode.TRIPLE_FOCUS_TOP -> when (axis) {
                Axis.H_PRIMARY -> current.withFocusMainRatio(rawRatio)
                Axis.V_PRIMARY -> current.withFocusSubRatio(rawRatio)
                else -> current
            }
            LayoutMode.TRIPLE_FOCUS_LEFT -> when (axis) {
                Axis.V_PRIMARY -> current.withFocusMainRatio(rawRatio)
                Axis.H_PRIMARY -> current.withFocusSubRatio(rawRatio)
                else -> current
            }
            LayoutMode.QUAD -> when (axis) {
                Axis.H_PRIMARY -> current.withQuadRowRatio(rawRatio)
                Axis.V_PRIMARY -> current.withQuadColRatio(rawRatio)
                else -> current
            }
            LayoutMode.QUAD_FOCUS_TOP, LayoutMode.QUAD_FOCUS_LEFT ->
                current.withFocusMainRatio(rawRatio)
            LayoutMode.SIX_PORTRAIT -> when (axis) {
                Axis.V_PRIMARY -> current.withQuadColRatio(rawRatio)
                Axis.H_PRIMARY -> current.withGridRowFirstRatio(rawRatio)
                Axis.H_SECONDARY -> current.withGridRowSecondRatio(rawRatio)
                else -> current
            }
            LayoutMode.SIX_LANDSCAPE -> when (axis) {
                Axis.H_PRIMARY -> current.withQuadRowRatio(rawRatio)
                Axis.V_PRIMARY -> current.withGridColFirstRatio(rawRatio)
                Axis.V_SECONDARY -> current.withGridColSecondRatio(rawRatio)
                else -> current
            }
            LayoutMode.NINE -> when (axis) {
                Axis.H_PRIMARY -> current.withGridRowFirstRatio(rawRatio)
                Axis.H_SECONDARY -> current.withGridRowSecondRatio(rawRatio)
                Axis.V_PRIMARY -> current.withGridColFirstRatio(rawRatio)
                Axis.V_SECONDARY -> current.withGridColSecondRatio(rawRatio)
                Axis.WIPE_COMPARE -> current
            }
            LayoutMode.SINGLE -> current
        }
    }
}
