package dev.lexix.multigridplay.model

enum class LayoutMode(val visibleCount: Int) {
    SINGLE(1),
    DUAL_VERTICAL(2),
    DUAL_HORIZONTAL(2),
    TRIPLE_VERTICAL(3),
    TRIPLE_HORIZONTAL(3),
    QUAD(4);

    val isDual: Boolean
        get() = this == DUAL_VERTICAL || this == DUAL_HORIZONTAL

    val isTriple: Boolean
        get() = this == TRIPLE_VERTICAL || this == TRIPLE_HORIZONTAL

    val isFlippable: Boolean
        get() = isDual || isTriple

    fun flippedOrientation(): LayoutMode = when (this) {
        DUAL_VERTICAL -> DUAL_HORIZONTAL
        DUAL_HORIZONTAL -> DUAL_VERTICAL
        TRIPLE_VERTICAL -> TRIPLE_HORIZONTAL
        TRIPLE_HORIZONTAL -> TRIPLE_VERTICAL
        else -> this
    }
}
