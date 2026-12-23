package dev.lexix.multigridplay.model

/**
 * Pure normalized grid tile placement math for offline MP4 collage export (#33).
 *
 * Coordinates use Media3 VideoCompositor / StaticOverlaySettings NDC space:
 *   x in [-1f (left), +1f (right)], y in [-1f (bottom), +1f (top)].
 */
data class CollageTilePlacement(
    val slotIndex: Int,
    val leftFraction: Float,
    val topFraction: Float,
    val rightFraction: Float,
    val bottomFraction: Float
) {
    val scaleX: Float
        get() = (rightFraction - leftFraction).coerceIn(0.05f, 1.0f)

    val scaleY: Float
        get() = (bottomFraction - topFraction).coerceIn(0.05f, 1.0f)

    /** Center X in OpenGL/Media3 NDC [-1, +1] (left=-1, right=+1). */
    val backgroundAnchorX: Float
        get() = (leftFraction + rightFraction) - 1.0f

    /** Center Y in OpenGL/Media3 NDC [-1, +1] (bottom=-1, top=+1). */
    val backgroundAnchorY: Float
        get() = 1.0f - (topFraction + bottomFraction)
}

object CollageExportLayout {

    fun computePlacements(
        layoutMode: LayoutMode,
        ratios: SplitRatios,
        soloSlotIndex: Int? = null
    ): List<CollageTilePlacement> {
        if (soloSlotIndex != null) {
            return listOf(CollageTilePlacement(soloSlotIndex, 0f, 0f, 1f, 1f))
        }
        return when (layoutMode) {
            LayoutMode.SINGLE -> listOf(
                CollageTilePlacement(0, 0f, 0f, 1f, 1f)
            )
            LayoutMode.DUAL_VERTICAL -> listOf(
                CollageTilePlacement(0, 0f, 0f, 1f, ratios.dualRatio),
                CollageTilePlacement(1, 0f, ratios.dualRatio, 1f, 1f)
            )
            LayoutMode.DUAL_HORIZONTAL -> listOf(
                CollageTilePlacement(0, 0f, 0f, ratios.dualRatio, 1f),
                CollageTilePlacement(1, ratios.dualRatio, 0f, 1f, 1f)
            )
            LayoutMode.TRIPLE_VERTICAL -> listOf(
                CollageTilePlacement(0, 0f, 0f, 1f, ratios.tripleFirstRatio),
                CollageTilePlacement(1, 0f, ratios.tripleFirstRatio, 1f, ratios.tripleSecondRatio),
                CollageTilePlacement(2, 0f, ratios.tripleSecondRatio, 1f, 1f)
            )
            LayoutMode.TRIPLE_HORIZONTAL -> listOf(
                CollageTilePlacement(0, 0f, 0f, ratios.tripleFirstRatio, 1f),
                CollageTilePlacement(1, ratios.tripleFirstRatio, 0f, ratios.tripleSecondRatio, 1f),
                CollageTilePlacement(2, ratios.tripleSecondRatio, 0f, 1f, 1f)
            )
            LayoutMode.TRIPLE_FOCUS_TOP -> listOf(
                CollageTilePlacement(0, 0f, 0f, 1f, ratios.focusMainRatio),
                CollageTilePlacement(1, 0f, ratios.focusMainRatio, ratios.focusSubRatio, 1f),
                CollageTilePlacement(2, ratios.focusSubRatio, ratios.focusMainRatio, 1f, 1f)
            )
            LayoutMode.TRIPLE_FOCUS_LEFT -> listOf(
                CollageTilePlacement(0, 0f, 0f, ratios.focusMainRatio, 1f),
                CollageTilePlacement(1, ratios.focusMainRatio, 0f, 1f, ratios.focusSubRatio),
                CollageTilePlacement(2, ratios.focusMainRatio, ratios.focusSubRatio, 1f, 1f)
            )
            LayoutMode.QUAD -> listOf(
                CollageTilePlacement(0, 0f, 0f, ratios.quadColRatio, ratios.quadRowRatio),
                CollageTilePlacement(1, ratios.quadColRatio, 0f, 1f, ratios.quadRowRatio),
                CollageTilePlacement(2, 0f, ratios.quadRowRatio, ratios.quadColRatio, 1f),
                CollageTilePlacement(3, ratios.quadColRatio, ratios.quadRowRatio, 1f, 1f)
            )
            LayoutMode.QUAD_FOCUS_TOP -> listOf(
                CollageTilePlacement(0, 0f, 0f, 1f, ratios.focusMainRatio),
                CollageTilePlacement(1, 0f, ratios.focusMainRatio, THIRD, 1f),
                CollageTilePlacement(2, THIRD, ratios.focusMainRatio, TWO_THIRDS, 1f),
                CollageTilePlacement(3, TWO_THIRDS, ratios.focusMainRatio, 1f, 1f)
            )
            LayoutMode.QUAD_FOCUS_LEFT -> listOf(
                CollageTilePlacement(0, 0f, 0f, ratios.focusMainRatio, 1f),
                CollageTilePlacement(1, ratios.focusMainRatio, 0f, 1f, THIRD),
                CollageTilePlacement(2, ratios.focusMainRatio, THIRD, 1f, TWO_THIRDS),
                CollageTilePlacement(3, ratios.focusMainRatio, TWO_THIRDS, 1f, 1f)
            )
            LayoutMode.SIX_PORTRAIT -> {
                val c = ratios.quadColRatio
                val r1 = ratios.gridRowFirstRatio
                val r2 = ratios.gridRowSecondRatio
                listOf(
                    CollageTilePlacement(0, 0f, 0f, c, r1),
                    CollageTilePlacement(1, c, 0f, 1f, r1),
                    CollageTilePlacement(2, 0f, r1, c, r2),
                    CollageTilePlacement(3, c, r1, 1f, r2),
                    CollageTilePlacement(4, 0f, r2, c, 1f),
                    CollageTilePlacement(5, c, r2, 1f, 1f)
                )
            }
            LayoutMode.SIX_LANDSCAPE -> {
                val c1 = ratios.gridColFirstRatio
                val c2 = ratios.gridColSecondRatio
                val r = ratios.quadRowRatio
                listOf(
                    CollageTilePlacement(0, 0f, 0f, c1, r),
                    CollageTilePlacement(1, c1, 0f, c2, r),
                    CollageTilePlacement(2, c2, 0f, 1f, r),
                    CollageTilePlacement(3, 0f, r, c1, 1f),
                    CollageTilePlacement(4, c1, r, c2, 1f),
                    CollageTilePlacement(5, c2, r, 1f, 1f)
                )
            }
            LayoutMode.NINE -> {
                val cols = listOf(0f, ratios.gridColFirstRatio, ratios.gridColSecondRatio, 1f)
                val rows = listOf(0f, ratios.gridRowFirstRatio, ratios.gridRowSecondRatio, 1f)
                val out = mutableListOf<CollageTilePlacement>()
                var idx = 0
                for (r in 0 until 3) {
                    for (c in 0 until 3) {
                        out.add(CollageTilePlacement(idx++, cols[c], rows[r], cols[c + 1], rows[r + 1]))
                    }
                }
                out
            }
        }
    }

    fun outputDimensions(layoutMode: LayoutMode, isLandscape: Boolean): Pair<Int, Int> {
        val horizontalLayout = layoutMode == LayoutMode.DUAL_HORIZONTAL ||
            layoutMode == LayoutMode.TRIPLE_HORIZONTAL ||
            layoutMode == LayoutMode.TRIPLE_FOCUS_LEFT ||
            layoutMode == LayoutMode.QUAD_FOCUS_LEFT ||
            layoutMode == LayoutMode.SIX_LANDSCAPE
        val verticalLayout = layoutMode == LayoutMode.DUAL_VERTICAL ||
            layoutMode == LayoutMode.TRIPLE_VERTICAL ||
            layoutMode == LayoutMode.TRIPLE_FOCUS_TOP ||
            layoutMode == LayoutMode.QUAD_FOCUS_TOP ||
            layoutMode == LayoutMode.SIX_PORTRAIT
        return when {
            horizontalLayout -> 1280 to 720
            verticalLayout -> 720 to 1280
            isLandscape -> 1280 to 720
            else -> 720 to 1280
        }
    }

    private const val THIRD: Float = 1f / 3f
    private const val TWO_THIRDS: Float = 2f / 3f
}
