package dev.lexix.multigridplay.ui

import android.view.View
import androidx.constraintlayout.widget.ConstraintSet
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.databinding.ActivityMainBinding
import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState

/**
 * Applies ConstraintLayout slot positions, split guidelines, and draggable divider visibility
 * for every symmetric, asymmetric focus, and solo layout mode.
 */
object GridConstraintApplier {

    fun applyGuidelineRatios(binding: ActivityMainBinding, state: MultiPlayerState) {
        if (state.isCompareWipeMode) {
            binding.guideVPrimary.setGuidelinePercent(state.compareWipeFraction)
            return
        }
        val r = state.splitRatios
        when (state.layoutMode) {
            LayoutMode.DUAL_VERTICAL -> binding.guideHPrimary.setGuidelinePercent(r.dualRatio)
            LayoutMode.DUAL_HORIZONTAL -> binding.guideVPrimary.setGuidelinePercent(r.dualRatio)
            LayoutMode.TRIPLE_VERTICAL -> {
                binding.guideHPrimary.setGuidelinePercent(r.tripleFirstRatio)
                binding.guideHSecondary.setGuidelinePercent(r.tripleSecondRatio)
            }
            LayoutMode.TRIPLE_HORIZONTAL -> {
                binding.guideVPrimary.setGuidelinePercent(r.tripleFirstRatio)
                binding.guideVSecondary.setGuidelinePercent(r.tripleSecondRatio)
            }
            LayoutMode.TRIPLE_FOCUS_TOP -> {
                binding.guideHPrimary.setGuidelinePercent(r.focusMainRatio)
                binding.guideVPrimary.setGuidelinePercent(r.focusSubRatio)
            }
            LayoutMode.TRIPLE_FOCUS_LEFT -> {
                binding.guideVPrimary.setGuidelinePercent(r.focusMainRatio)
                binding.guideHPrimary.setGuidelinePercent(r.focusSubRatio)
            }
            LayoutMode.QUAD -> {
                binding.guideHPrimary.setGuidelinePercent(r.quadRowRatio)
                binding.guideVPrimary.setGuidelinePercent(r.quadColRatio)
            }
            LayoutMode.QUAD_FOCUS_TOP -> binding.guideHPrimary.setGuidelinePercent(r.focusMainRatio)
            LayoutMode.QUAD_FOCUS_LEFT -> binding.guideVPrimary.setGuidelinePercent(r.focusMainRatio)
            LayoutMode.SIX_PORTRAIT -> {
                binding.guideVPrimary.setGuidelinePercent(r.quadColRatio)
                binding.guideHPrimary.setGuidelinePercent(r.gridRowFirstRatio)
                binding.guideHSecondary.setGuidelinePercent(r.gridRowSecondRatio)
            }
            LayoutMode.SIX_LANDSCAPE -> {
                binding.guideHPrimary.setGuidelinePercent(r.quadRowRatio)
                binding.guideVPrimary.setGuidelinePercent(r.gridColFirstRatio)
                binding.guideVSecondary.setGuidelinePercent(r.gridColSecondRatio)
            }
            LayoutMode.NINE -> {
                binding.guideHPrimary.setGuidelinePercent(r.gridRowFirstRatio)
                binding.guideHSecondary.setGuidelinePercent(r.gridRowSecondRatio)
                binding.guideVPrimary.setGuidelinePercent(r.gridColFirstRatio)
                binding.guideVSecondary.setGuidelinePercent(r.gridColSecondRatio)
            }
            LayoutMode.SINGLE -> Unit
        }
    }

    fun applyGridConstraints(binding: ActivityMainBinding, state: MultiPlayerState) {
        val set = ConstraintSet()
        set.clone(binding.slotContainer)

        val slotIds = intArrayOf(
            R.id.slot0, R.id.slot1, R.id.slot2,
            R.id.slot3, R.id.slot4, R.id.slot5,
            R.id.slot6, R.id.slot7, R.id.slot8
        )
        slotIds.forEach { id ->
            set.clear(id, ConstraintSet.TOP)
            set.clear(id, ConstraintSet.BOTTOM)
            set.clear(id, ConstraintSet.START)
            set.clear(id, ConstraintSet.END)
            set.setVisibility(id, View.GONE)
        }

        val dividerIds = intArrayOf(
            R.id.dividerH1, R.id.dividerH2, R.id.dividerV1, R.id.dividerV2,
            R.id.dividerWipe, R.id.wipeLabelsRow
        )
        dividerIds.forEach { id ->
            set.setVisibility(id, View.GONE)
        }
        binding.slot1.elevation = 0f
        // Reset divider spans to full container before narrowing in focus layouts
        set.connect(R.id.dividerH1, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
        set.connect(R.id.dividerH1, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
        set.connect(R.id.dividerV1, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
        set.connect(R.id.dividerV1, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)

        val solo = state.soloSlotIndex
        if (solo != null) {
            constrainFull(set, slotIds[solo])
        } else if (state.isCompareWipeMode) {
            constrainFull(set, slotIds[0])
            constrainFull(set, slotIds[1])
            binding.slot1.elevation = 2f
            set.setVisibility(R.id.dividerWipe, View.VISIBLE)
            set.setVisibility(R.id.wipeLabelsRow, View.VISIBLE)
        } else {
            when (state.layoutMode) {
                LayoutMode.SINGLE -> {
                    constrainFull(set, slotIds[0])
                }
                LayoutMode.DUAL_VERTICAL -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[1], R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                }
                LayoutMode.DUAL_HORIZONTAL -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[1], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                }
                LayoutMode.TRIPLE_VERTICAL -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[1], R.id.guideHPrimary, R.id.guideHSecondary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[2], R.id.guideHSecondary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                    set.setVisibility(R.id.dividerH2, View.VISIBLE)
                }
                LayoutMode.TRIPLE_HORIZONTAL -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[1], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary, R.id.guideVSecondary)
                    constrainBox(set, slotIds[2], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVSecondary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                    set.setVisibility(R.id.dividerV2, View.VISIBLE)
                }
                LayoutMode.TRIPLE_FOCUS_TOP -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[1], R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[2], R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                    set.connect(R.id.dividerV1, ConstraintSet.TOP, R.id.guideHPrimary, ConstraintSet.BOTTOM)
                    set.connect(R.id.dividerV1, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                }
                LayoutMode.TRIPLE_FOCUS_LEFT -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[1], ConstraintSet.PARENT_ID, R.id.guideHPrimary, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[2], R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                    set.connect(R.id.dividerH1, ConstraintSet.START, R.id.guideVPrimary, ConstraintSet.END)
                    set.connect(R.id.dividerH1, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                }
                LayoutMode.QUAD -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[1], ConstraintSet.PARENT_ID, R.id.guideHPrimary, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[2], R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[3], R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                }
                LayoutMode.QUAD_FOCUS_TOP -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[1], R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVFixed33)
                    constrainBox(set, slotIds[2], R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVFixed33, R.id.guideVFixed66)
                    constrainBox(set, slotIds[3], R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVFixed66, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                }
                LayoutMode.QUAD_FOCUS_LEFT -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[1], ConstraintSet.PARENT_ID, R.id.guideHFixed33, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[2], R.id.guideHFixed33, R.id.guideHFixed66, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[3], R.id.guideHFixed66, ConstraintSet.PARENT_ID, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                }
                LayoutMode.SIX_PORTRAIT -> {
                    val rows = intArrayOf(ConstraintSet.PARENT_ID, R.id.guideHPrimary, R.id.guideHSecondary, ConstraintSet.PARENT_ID)
                    val cols = intArrayOf(ConstraintSet.PARENT_ID, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    var idx = 0
                    for (r in 0 until 3) {
                        for (c in 0 until 2) {
                            constrainBox(set, slotIds[idx++], rows[r], rows[r + 1], cols[c], cols[c + 1])
                        }
                    }
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                    set.setVisibility(R.id.dividerH2, View.VISIBLE)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                }
                LayoutMode.SIX_LANDSCAPE -> {
                    val rows = intArrayOf(ConstraintSet.PARENT_ID, R.id.guideHPrimary, ConstraintSet.PARENT_ID)
                    val cols = intArrayOf(ConstraintSet.PARENT_ID, R.id.guideVPrimary, R.id.guideVSecondary, ConstraintSet.PARENT_ID)
                    var idx = 0
                    for (r in 0 until 2) {
                        for (c in 0 until 3) {
                            constrainBox(set, slotIds[idx++], rows[r], rows[r + 1], cols[c], cols[c + 1])
                        }
                    }
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                    set.setVisibility(R.id.dividerV2, View.VISIBLE)
                }
                LayoutMode.NINE -> {
                    val rows = intArrayOf(ConstraintSet.PARENT_ID, R.id.guideHPrimary, R.id.guideHSecondary, ConstraintSet.PARENT_ID)
                    val cols = intArrayOf(ConstraintSet.PARENT_ID, R.id.guideVPrimary, R.id.guideVSecondary, ConstraintSet.PARENT_ID)
                    var idx = 0
                    for (r in 0 until 3) {
                        for (c in 0 until 3) {
                            constrainBox(set, slotIds[idx++], rows[r], rows[r + 1], cols[c], cols[c + 1])
                        }
                    }
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                    set.setVisibility(R.id.dividerH2, View.VISIBLE)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                    set.setVisibility(R.id.dividerV2, View.VISIBLE)
                }
            }
        }

        set.applyTo(binding.slotContainer)
    }

    private fun constrainFull(set: ConstraintSet, id: Int) {
        constrainBox(set, id, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
    }

    private fun constrainBox(
        set: ConstraintSet,
        id: Int,
        topTarget: Int,
        bottomTarget: Int,
        startTarget: Int,
        endTarget: Int
    ) {
        set.setVisibility(id, View.VISIBLE)
        val topSide = if (topTarget == ConstraintSet.PARENT_ID) ConstraintSet.TOP else ConstraintSet.BOTTOM
        val bottomSide = if (bottomTarget == ConstraintSet.PARENT_ID) ConstraintSet.BOTTOM else ConstraintSet.TOP
        val startSide = if (startTarget == ConstraintSet.PARENT_ID) ConstraintSet.START else ConstraintSet.END
        val endSide = if (endTarget == ConstraintSet.PARENT_ID) ConstraintSet.END else ConstraintSet.START

        set.connect(id, ConstraintSet.TOP, topTarget, topSide)
        set.connect(id, ConstraintSet.BOTTOM, bottomTarget, bottomSide)
        set.connect(id, ConstraintSet.START, startTarget, startSide)
        set.connect(id, ConstraintSet.END, endTarget, endSide)
    }
}
