package dev.lexix.multigridplay.model

data class SplitRatios(
    val dualRatio: Float = DEFAULT_HALF,
    val focusMainRatio: Float = DEFAULT_FOCUS_MAIN,
    val focusSubRatio: Float = DEFAULT_HALF,
    val quadRowRatio: Float = DEFAULT_HALF,
    val quadColRatio: Float = DEFAULT_HALF,
    val tripleFirstRatio: Float = DEFAULT_THIRD,
    val tripleSecondRatio: Float = DEFAULT_TWO_THIRDS,
    val gridRowFirstRatio: Float = DEFAULT_THIRD,
    val gridRowSecondRatio: Float = DEFAULT_TWO_THIRDS,
    val gridColFirstRatio: Float = DEFAULT_THIRD,
    val gridColSecondRatio: Float = DEFAULT_TWO_THIRDS
) {
    fun withDualRatio(raw: Float): SplitRatios =
        copy(dualRatio = raw.coerceIn(MIN_SPLIT, MAX_SPLIT))

    fun withFocusMainRatio(raw: Float): SplitRatios =
        copy(focusMainRatio = raw.coerceIn(MIN_FOCUS_MAIN, MAX_SPLIT))

    fun withFocusSubRatio(raw: Float): SplitRatios =
        copy(focusSubRatio = raw.coerceIn(MIN_SPLIT, MAX_SPLIT))

    fun withQuadRowRatio(raw: Float): SplitRatios =
        copy(quadRowRatio = raw.coerceIn(MIN_SPLIT, MAX_SPLIT))

    fun withQuadColRatio(raw: Float): SplitRatios =
        copy(quadColRatio = raw.coerceIn(MIN_SPLIT, MAX_SPLIT))

    fun withTripleFirstRatio(raw: Float): SplitRatios {
        val maxAllowed = (tripleSecondRatio - MIN_TRIPLE_GAP).coerceAtLeast(MIN_TRIPLE_EDGE)
        return copy(tripleFirstRatio = raw.coerceIn(MIN_TRIPLE_EDGE, maxAllowed))
    }

    fun withTripleSecondRatio(raw: Float): SplitRatios {
        val minAllowed = (tripleFirstRatio + MIN_TRIPLE_GAP).coerceAtMost(MAX_TRIPLE_EDGE)
        return copy(tripleSecondRatio = raw.coerceIn(minAllowed, MAX_TRIPLE_EDGE))
    }

    fun withGridRowFirstRatio(raw: Float): SplitRatios {
        val maxAllowed = (gridRowSecondRatio - MIN_TRIPLE_GAP).coerceAtLeast(MIN_TRIPLE_EDGE)
        return copy(gridRowFirstRatio = raw.coerceIn(MIN_TRIPLE_EDGE, maxAllowed))
    }

    fun withGridRowSecondRatio(raw: Float): SplitRatios {
        val minAllowed = (gridRowFirstRatio + MIN_TRIPLE_GAP).coerceAtMost(MAX_TRIPLE_EDGE)
        return copy(gridRowSecondRatio = raw.coerceIn(minAllowed, MAX_TRIPLE_EDGE))
    }

    fun withGridColFirstRatio(raw: Float): SplitRatios {
        val maxAllowed = (gridColSecondRatio - MIN_TRIPLE_GAP).coerceAtLeast(MIN_TRIPLE_EDGE)
        return copy(gridColFirstRatio = raw.coerceIn(MIN_TRIPLE_EDGE, maxAllowed))
    }

    fun withGridColSecondRatio(raw: Float): SplitRatios {
        val minAllowed = (gridColFirstRatio + MIN_TRIPLE_GAP).coerceAtMost(MAX_TRIPLE_EDGE)
        return copy(gridColSecondRatio = raw.coerceIn(minAllowed, MAX_TRIPLE_EDGE))
    }

    fun resetForMode(mode: LayoutMode): SplitRatios = when (mode) {
        LayoutMode.DUAL_VERTICAL, LayoutMode.DUAL_HORIZONTAL ->
            copy(dualRatio = DEFAULT_HALF)
        LayoutMode.TRIPLE_VERTICAL, LayoutMode.TRIPLE_HORIZONTAL ->
            copy(tripleFirstRatio = DEFAULT_THIRD, tripleSecondRatio = DEFAULT_TWO_THIRDS)
        LayoutMode.TRIPLE_FOCUS_TOP, LayoutMode.TRIPLE_FOCUS_LEFT,
        LayoutMode.QUAD_FOCUS_TOP, LayoutMode.QUAD_FOCUS_LEFT ->
            copy(focusMainRatio = DEFAULT_FOCUS_MAIN, focusSubRatio = DEFAULT_HALF)
        LayoutMode.QUAD ->
            copy(quadRowRatio = DEFAULT_HALF, quadColRatio = DEFAULT_HALF)
        LayoutMode.SIX_PORTRAIT ->
            copy(quadColRatio = DEFAULT_HALF, gridRowFirstRatio = DEFAULT_THIRD, gridRowSecondRatio = DEFAULT_TWO_THIRDS)
        LayoutMode.SIX_LANDSCAPE ->
            copy(quadRowRatio = DEFAULT_HALF, gridColFirstRatio = DEFAULT_THIRD, gridColSecondRatio = DEFAULT_TWO_THIRDS)
        LayoutMode.NINE ->
            copy(
                gridRowFirstRatio = DEFAULT_THIRD,
                gridRowSecondRatio = DEFAULT_TWO_THIRDS,
                gridColFirstRatio = DEFAULT_THIRD,
                gridColSecondRatio = DEFAULT_TWO_THIRDS
            )
        LayoutMode.SINGLE -> this
    }

    companion object {
        const val DEFAULT_HALF: Float = 0.5f
        const val DEFAULT_FOCUS_MAIN: Float = 0.65f
        const val DEFAULT_THIRD: Float = 0.3333f
        const val DEFAULT_TWO_THIRDS: Float = 0.6667f

        const val MIN_SPLIT: Float = 0.20f
        const val MAX_SPLIT: Float = 0.80f
        const val MIN_FOCUS_MAIN: Float = 0.25f
        const val MIN_TRIPLE_EDGE: Float = 0.15f
        const val MAX_TRIPLE_EDGE: Float = 0.85f
        const val MIN_TRIPLE_GAP: Float = 0.15f
    }
}
