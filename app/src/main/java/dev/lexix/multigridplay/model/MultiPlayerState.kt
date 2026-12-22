package dev.lexix.multigridplay.model

import java.util.Locale

data class MultiPlayerState(
    val layoutMode: LayoutMode = LayoutMode.DUAL_VERTICAL,
    val soloSlotIndex: Int? = null,
    val swapSourceSlotIndex: Int? = null,
    val isImmersive: Boolean = false,
    val splitRatios: SplitRatios = SplitRatios(),
    val slots: List<SlotState> = List(MAX_SLOTS) { SlotState(index = it) }
) {
    init {
        require(slots.size == MAX_SLOTS) { "slots size must be $MAX_SLOTS" }
        require(soloSlotIndex == null || soloSlotIndex in 0 until MAX_SLOTS) {
            "soloSlotIndex out of bounds: $soloSlotIndex"
        }
        require(swapSourceSlotIndex == null || swapSourceSlotIndex in 0 until MAX_SLOTS) {
            "swapSourceSlotIndex out of bounds: $swapSourceSlotIndex"
        }
    }

    fun visibleSlotIndices(): List<Int> {
        val solo = soloSlotIndex
        return if (solo != null) {
            listOf(solo)
        } else {
            (0 until layoutMode.visibleCount).toList()
        }
    }

    fun hiddenSlotIndices(): List<Int> {
        val visible = visibleSlotIndices().toSet()
        return (0 until MAX_SLOTS).filter { it !in visible }
    }

    fun hasAnyVisiblePlaying(): Boolean {
        return visibleSlotIndices().any { slots[it].hasMedia && slots[it].isPlaying }
    }

    fun withLayoutMode(mode: LayoutMode): MultiPlayerState {
        val next = copy(layoutMode = mode, soloSlotIndex = null, swapSourceSlotIndex = null)
        return next.pauseHiddenSlots()
    }

    fun cycleLayoutVariant(preferHorizontal: Boolean = false): MultiPlayerState {
        if (!layoutMode.hasVariants) return this
        return copy(
            layoutMode = layoutMode.nextVariant(preferHorizontal),
            soloSlotIndex = null,
            swapSourceSlotIndex = null
        ).pauseHiddenSlots()
    }

    fun adaptOrientation(isLandscape: Boolean): MultiPlayerState {
        if (soloSlotIndex != null) return this
        val adapted = layoutMode.adaptedForOrientation(isLandscape)
        return if (adapted == layoutMode) this else withLayoutMode(adapted)
    }

    fun withSplitRatios(ratios: SplitRatios): MultiPlayerState {
        return copy(splitRatios = ratios)
    }

    fun resetSplitRatiosForCurrentMode(): MultiPlayerState {
        return copy(splitRatios = splitRatios.resetForMode(layoutMode))
    }

    fun startSwap(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS || soloSlotIndex != null || layoutMode == LayoutMode.SINGLE) {
            return this
        }
        val nextSource = if (swapSourceSlotIndex == slotIndex) null else slotIndex
        return copy(
            swapSourceSlotIndex = nextSource,
            slots = slots.map { it.copy(controlsVisible = false) }
        )
    }

    fun cancelSwap(): MultiPlayerState {
        if (swapSourceSlotIndex == null) return this
        return copy(swapSourceSlotIndex = null)
    }

    fun swapSlots(firstIndex: Int, secondIndex: Int): MultiPlayerState {
        if (firstIndex !in 0 until MAX_SLOTS || secondIndex !in 0 until MAX_SLOTS) return this
        if (firstIndex == secondIndex) return copy(swapSourceSlotIndex = null)

        val updated = slots.toMutableList()
        val first = updated[firstIndex]
        val second = updated[secondIndex]
        updated[firstIndex] = second.copy(index = firstIndex, controlsVisible = false)
        updated[secondIndex] = first.copy(index = secondIndex, controlsVisible = false)

        return copy(
            swapSourceSlotIndex = null,
            slots = updated.toList()
        ).pauseHiddenSlots()
    }

    fun toggleSolo(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val nextSolo = if (soloSlotIndex == slotIndex) null else slotIndex
        return copy(soloSlotIndex = nextSolo, swapSourceSlotIndex = null).pauseHiddenSlots()
    }

    fun exitSolo(): MultiPlayerState {
        if (soloSlotIndex == null) return this
        return copy(soloSlotIndex = null)
    }

    fun withImmersive(immersive: Boolean): MultiPlayerState {
        return copy(isImmersive = immersive)
    }

    fun assignSingle(slotIndex: Int, uriString: String, displayName: String): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS || uriString.isBlank()) return this
        return updateSlot(slotIndex) { slot ->
            slot.copy(
                uriString = uriString,
                displayName = displayName.ifBlank { "Video ${slotIndex + 1}" },
                isPlaying = true,
                controlsVisible = false,
                externalSubtitleUri = null,
                externalSubtitleName = "",
                subtitlesEnabled = false,
                hasEmbeddedSubtitles = false,
                errorMessage = null
            )
        }
    }

    fun assignMultiple(
        items: List<Pair<String, String>>,
        preferHorizontal: Boolean = false
    ): MultiPlayerState {
        val valid = items.filter { it.first.isNotBlank() }.take(MAX_SLOTS)
        if (valid.isEmpty()) return this

        val targetMode = when {
            valid.size >= 4 -> if (layoutMode.isQuad) layoutMode else LayoutMode.QUAD
            valid.size == 3 -> if (layoutMode.isTriple) layoutMode else {
                if (preferHorizontal) LayoutMode.TRIPLE_HORIZONTAL else LayoutMode.TRIPLE_VERTICAL
            }
            valid.size == 2 && layoutMode == LayoutMode.SINGLE ->
                if (preferHorizontal) LayoutMode.DUAL_HORIZONTAL else LayoutMode.DUAL_VERTICAL
            else -> layoutMode
        }

        var next = copy(layoutMode = targetMode, soloSlotIndex = null, swapSourceSlotIndex = null)
        val visible = next.visibleSlotIndices()
        val emptyVisible = visible.filter { !next.slots[it].hasMedia }
        val targetIndices = if (emptyVisible.size >= valid.size) {
            emptyVisible.take(valid.size)
        } else {
            visible.take(valid.size)
        }

        for (i in valid.indices) {
            val slotIdx = targetIndices[i]
            val (uri, name) = valid[i]
            next = next.assignSingle(slotIdx, uri, name)
        }
        return next.pauseHiddenSlots()
    }

    fun clearSlot(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val nextSolo = if (soloSlotIndex == slotIndex) null else soloSlotIndex
        val nextSwap = if (swapSourceSlotIndex == slotIndex) null else swapSourceSlotIndex
        return copy(soloSlotIndex = nextSolo, swapSourceSlotIndex = nextSwap).updateSlot(slotIndex) {
            SlotState(index = slotIndex)
        }
    }

    fun setPlaying(slotIndex: Int, playing: Boolean): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { slot ->
            if (!slot.hasMedia) slot else slot.copy(isPlaying = playing)
        }
    }

    fun setAllVisiblePlaying(playing: Boolean): MultiPlayerState {
        val visible = visibleSlotIndices().toSet()
        return copy(
            slots = slots.map { slot ->
                if (slot.index in visible && slot.hasMedia) {
                    slot.copy(isPlaying = playing)
                } else {
                    slot
                }
            }
        )
    }

    fun setVolume(slotIndex: Int, rawVolume: Float): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val clamped = rawVolume.coerceIn(0f, 1f)
        return updateSlot(slotIndex) { slot ->
            if (clamped == 0f) {
                slot.copy(volume = 0f, isMuted = true)
            } else {
                slot.copy(volume = clamped, lastNonZeroVolume = clamped, isMuted = false)
            }
        }
    }

    fun toggleMute(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { slot ->
            if (slot.isMuted || slot.volume == 0f) {
                val restored = slot.lastNonZeroVolume.coerceIn(0.1f, 1f)
                slot.copy(isMuted = false, volume = restored)
            } else {
                slot.copy(isMuted = true, lastNonZeroVolume = slot.volume.coerceIn(0.1f, 1f))
            }
        }
    }

    fun toggleLoop(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { slot ->
            slot.copy(isLooping = !slot.isLooping)
        }
    }

    fun cycleSpeed(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { slot ->
            val currentIdx = SlotState.SPEED_STEPS.indexOfFirst { it == slot.speed }
            val nextSpeed = if (currentIdx < 0) {
                1.0f
            } else {
                SlotState.SPEED_STEPS[(currentIdx + 1) % SlotState.SPEED_STEPS.size]
            }
            slot.copy(speed = nextSpeed)
        }
    }

    fun toggleResize(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { slot ->
            slot.copy(isZoomFill = !slot.isZoomFill)
        }
    }

    fun setExternalSubtitle(slotIndex: Int, uriString: String, displayName: String): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS || uriString.isBlank()) return this
        return updateSlot(slotIndex) { slot ->
            if (!slot.hasMedia) {
                slot
            } else {
                slot.copy(
                    externalSubtitleUri = uriString,
                    externalSubtitleName = displayName.ifBlank { "Subtitle" },
                    subtitlesEnabled = true
                )
            }
        }
    }

    fun setSubtitlesEnabled(slotIndex: Int, enabled: Boolean): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { slot ->
            if (!slot.hasMedia) slot else slot.copy(subtitlesEnabled = enabled)
        }
    }

    fun setHasEmbeddedSubtitles(slotIndex: Int, hasEmbedded: Boolean): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { slot ->
            if (!slot.hasMedia) slot else slot.copy(hasEmbeddedSubtitles = hasEmbedded)
        }
    }

    fun toggleControls(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { slot ->
            if (!slot.hasMedia) slot else slot.copy(controlsVisible = !slot.controlsVisible)
        }
    }

    fun setError(slotIndex: Int, errorMessage: String?): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { slot ->
            slot.copy(
                errorMessage = errorMessage,
                isPlaying = if (errorMessage != null) false else slot.isPlaying
            )
        }
    }

    private fun pauseHiddenSlots(): MultiPlayerState {
        val hidden = hiddenSlotIndices().toSet()
        return copy(
            slots = slots.map { slot ->
                if (slot.index in hidden && slot.isPlaying) {
                    slot.copy(isPlaying = false, controlsVisible = false)
                } else {
                    slot
                }
            }
        )
    }

    private fun updateSlot(slotIndex: Int, transform: (SlotState) -> SlotState): MultiPlayerState {
        val updated = slots.toMutableList()
        updated[slotIndex] = transform(updated[slotIndex])
        return copy(slots = updated.toList())
    }

    companion object {
        const val MAX_SLOTS: Int = 4

        fun formatTimeMs(timeMs: Long): String {
            if (timeMs <= 0L) return "00:00"
            val totalSeconds = timeMs / 1000L
            val seconds = totalSeconds % 60L
            val minutes = (totalSeconds / 60L) % 60L
            val hours = totalSeconds / 3600L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }
}
