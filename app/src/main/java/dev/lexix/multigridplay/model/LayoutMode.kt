package dev.lexix.multigridplay.model

enum class LayoutMode(val visibleCount: Int) {
    SINGLE(1),
    DUAL_VERTICAL(2),
    DUAL_HORIZONTAL(2),
    TRIPLE_VERTICAL(3),
    TRIPLE_HORIZONTAL(3),
    TRIPLE_FOCUS_TOP(3),
    TRIPLE_FOCUS_LEFT(3),
    QUAD(4),
    QUAD_FOCUS_TOP(4),
    QUAD_FOCUS_LEFT(4),
    SIX_PORTRAIT(6),
    SIX_LANDSCAPE(6),
    NINE(9);

    val isDual: Boolean
        get() = this == DUAL_VERTICAL || this == DUAL_HORIZONTAL

    val isTriple: Boolean
        get() = this == TRIPLE_VERTICAL ||
            this == TRIPLE_HORIZONTAL ||
            this == TRIPLE_FOCUS_TOP ||
            this == TRIPLE_FOCUS_LEFT

    val isQuad: Boolean
        get() = this == QUAD || this == QUAD_FOCUS_TOP || this == QUAD_FOCUS_LEFT

    val isSix: Boolean
        get() = this == SIX_PORTRAIT || this == SIX_LANDSCAPE

    val isNine: Boolean
        get() = this == NINE

    val hasVariants: Boolean
        get() = this != SINGLE && this != NINE

    val isAsymmetricFocus: Boolean
        get() = this == TRIPLE_FOCUS_TOP ||
            this == TRIPLE_FOCUS_LEFT ||
            this == QUAD_FOCUS_TOP ||
            this == QUAD_FOCUS_LEFT

    fun nextVariant(preferHorizontal: Boolean): LayoutMode = when (this) {
        DUAL_VERTICAL -> DUAL_HORIZONTAL
        DUAL_HORIZONTAL -> DUAL_VERTICAL

        TRIPLE_HORIZONTAL -> TRIPLE_FOCUS_LEFT
        TRIPLE_FOCUS_LEFT -> TRIPLE_FOCUS_TOP
        TRIPLE_FOCUS_TOP -> TRIPLE_VERTICAL
        TRIPLE_VERTICAL -> if (preferHorizontal) TRIPLE_HORIZONTAL else TRIPLE_FOCUS_TOP

        QUAD -> if (preferHorizontal) QUAD_FOCUS_LEFT else QUAD_FOCUS_TOP
        QUAD_FOCUS_TOP -> QUAD_FOCUS_LEFT
        QUAD_FOCUS_LEFT -> QUAD

        SIX_PORTRAIT -> SIX_LANDSCAPE
        SIX_LANDSCAPE -> SIX_PORTRAIT

        SINGLE -> SINGLE
        NINE -> NINE
    }

    fun adaptedForOrientation(isLandscape: Boolean): LayoutMode = when (this) {
        DUAL_VERTICAL, DUAL_HORIZONTAL -> if (isLandscape) DUAL_HORIZONTAL else DUAL_VERTICAL
        TRIPLE_VERTICAL, TRIPLE_HORIZONTAL -> if (isLandscape) TRIPLE_HORIZONTAL else TRIPLE_VERTICAL
        TRIPLE_FOCUS_TOP, TRIPLE_FOCUS_LEFT -> if (isLandscape) TRIPLE_FOCUS_LEFT else TRIPLE_FOCUS_TOP
        QUAD_FOCUS_TOP, QUAD_FOCUS_LEFT -> if (isLandscape) QUAD_FOCUS_LEFT else QUAD_FOCUS_TOP
        SIX_PORTRAIT, SIX_LANDSCAPE -> if (isLandscape) SIX_LANDSCAPE else SIX_PORTRAIT
        SINGLE, QUAD, NINE -> this
    }
}
