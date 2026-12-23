package dev.lexix.multigridplay.model

import java.util.Locale
import kotlin.math.abs

/**
 * Pure immutable model and target-position calculator for Master Seek (#18)
 * and Multi-Cam Reference Offset Lock (#19).
 */
data class SyncLockState(
    val isLocked: Boolean = false,
    val anchorSlotIndex: Int = 0,
    val offsetsMs: Map<Int, Long> = emptyMap()
) {
    val lockedSlotCount: Int
        get() = if (isLocked) offsetsMs.size else 0

    fun isSlotLocked(slotIndex: Int): Boolean {
        return isLocked && offsetsMs.containsKey(slotIndex)
    }

    fun offsetForSlot(slotIndex: Int): Long {
        return offsetsMs[slotIndex] ?: 0L
    }

    fun unlock(): SyncLockState = SyncLockState()

    fun withAdjustedOffset(slotIndex: Int, deltaMs: Long): SyncLockState {
        if (!isLocked || slotIndex == anchorSlotIndex || !offsetsMs.containsKey(slotIndex)) {
            return this
        }
        val updated = offsetsMs.toMutableMap()
        val current = updated[slotIndex] ?: 0L
        updated[slotIndex] = (current + deltaMs).coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)
        return copy(offsetsMs = updated.toMap())
    }

    fun withResetOffset(slotIndex: Int): SyncLockState {
        if (!isLocked || slotIndex == anchorSlotIndex || !offsetsMs.containsKey(slotIndex)) {
            return this
        }
        val updated = offsetsMs.toMutableMap()
        updated[slotIndex] = 0L
        return copy(offsetsMs = updated.toMap())
    }

    fun swapSlots(firstIndex: Int, secondIndex: Int): SyncLockState {
        if (!isLocked || firstIndex == secondIndex) return this
        val nextAnchor = when (anchorSlotIndex) {
            firstIndex -> secondIndex
            secondIndex -> firstIndex
            else -> anchorSlotIndex
        }
        val updated = mutableMapOf<Int, Long>()
        for ((idx, offset) in offsetsMs) {
            val mappedIdx = when (idx) {
                firstIndex -> secondIndex
                secondIndex -> firstIndex
                else -> idx
            }
            updated[mappedIdx] = offset
        }
        return copy(anchorSlotIndex = nextAnchor, offsetsMs = updated.toMap())
    }

    fun withoutSlot(slotIndex: Int): SyncLockState {
        if (!isLocked || !offsetsMs.containsKey(slotIndex)) return this
        val remaining = offsetsMs.filterKeys { it != slotIndex }
        if (remaining.size < 2) {
            return unlock()
        }
        if (slotIndex != anchorSlotIndex) {
            return copy(offsetsMs = remaining)
        }
        // Re-base remaining offsets to the lowest remaining slot index as the new anchor.
        val newAnchor = remaining.keys.min()
        val shift = remaining[newAnchor] ?: 0L
        val rebased = remaining.mapValues { (_, offset) -> offset - shift }
        return copy(anchorSlotIndex = newAnchor, offsetsMs = rebased)
    }

    fun retainVisibleSlots(visibleSlots: Set<Int>): SyncLockState {
        if (!isLocked) return this
        var current = this
        for (slotIdx in offsetsMs.keys) {
            if (slotIdx !in visibleSlots) {
                current = current.withoutSlot(slotIdx)
            }
        }
        return current
    }

    /**
     * Earliest anchor position at which every locked slot sits at >= 0 ms,
     * preserving exact relative offsets on synchronized restart.
     */
    fun computeSyncedStartAnchorMs(): Long {
        if (!isLocked || offsetsMs.isEmpty()) return 0L
        val minOffset = offsetsMs.values.minOrNull() ?: 0L
        return if (minOffset < 0L) -minOffset else 0L
    }

    /**
     * Computes clamped target positions for every locked slot given an anchor target timestamp.
     */
    fun computeSyncedTargets(
        anchorTargetMs: Long,
        durationsMs: Map<Int, Long>
    ): Map<Int, Long> {
        if (!isLocked) return emptyMap()
        val result = mutableMapOf<Int, Long>()
        for ((slotIdx, offset) in offsetsMs) {
            val rawTarget = anchorTargetMs + offset
            result[slotIdx] = clampPosition(rawTarget, durationsMs[slotIdx] ?: 0L)
        }
        return result
    }

    /**
     * When any locked slot is scrubbed directly to [sourcePosMs], derives the implied
     * anchor timestamp and computes lockstep target positions for all locked slots.
     */
    fun computeTargetsFromSlotSeek(
        sourceSlot: Int,
        sourcePosMs: Long,
        durationsMs: Map<Int, Long>
    ): Map<Int, Long> {
        if (!isLocked || !offsetsMs.containsKey(sourceSlot)) return emptyMap()
        val sourceOffset = offsetsMs[sourceSlot] ?: 0L
        val impliedAnchor = sourcePosMs - sourceOffset
        return computeSyncedTargets(impliedAnchor, durationsMs)
    }

    /**
     * Identifies non-anchor locked slots whose live playback position drifted beyond
     * [toleranceMs] from their expected offset relative to the anchor slot.
     * Skips slots whose expected target falls outside their playable duration.
     */
    fun computeDriftedSlots(
        currentPositionsMs: Map<Int, Long>,
        durationsMs: Map<Int, Long>,
        toleranceMs: Long = DEFAULT_DRIFT_TOLERANCE_MS
    ): Map<Int, Long> {
        if (!isLocked) return emptyMap()
        val anchorPos = currentPositionsMs[anchorSlotIndex] ?: return emptyMap()
        val corrections = mutableMapOf<Int, Long>()
        for ((slotIdx, offset) in offsetsMs) {
            if (slotIdx == anchorSlotIndex) continue
            val duration = durationsMs[slotIdx] ?: 0L
            val expected = anchorPos + offset
            if (expected < 0L) continue
            if (duration > 0L && expected >= duration - END_MARGIN_MS) continue
            val actual = currentPositionsMs[slotIdx] ?: continue
            if (abs(actual - expected) > toleranceMs) {
                corrections[slotIdx] = clampPosition(expected, duration)
            }
        }
        return corrections
    }

    companion object {
        const val MAX_OFFSET_MS: Long = 3_600_000L
        const val DEFAULT_DRIFT_TOLERANCE_MS: Long = 500L
        private const val END_MARGIN_MS: Long = 350L

        /**
         * Captures relative playback offsets from live slot positions.
         * Requires at least 2 visible slots with media; otherwise returns unlocked state.
         */
        fun captureFromPositions(
            visibleLoadedSlots: List<Int>,
            positionsMs: Map<Int, Long>
        ): SyncLockState {
            val distinct = visibleLoadedSlots.distinct().sorted()
            if (distinct.size < 2) return SyncLockState()
            val anchor = distinct.first()
            val anchorPos = (positionsMs[anchor] ?: 0L).coerceAtLeast(0L)
            val offsets = distinct.associateWith { slotIdx ->
                if (slotIdx == anchor) {
                    0L
                } else {
                    val slotPos = (positionsMs[slotIdx] ?: 0L).coerceAtLeast(0L)
                    (slotPos - anchorPos).coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)
                }
            }
            return SyncLockState(
                isLocked = true,
                anchorSlotIndex = anchor,
                offsetsMs = offsets
            )
        }

        /**
         * Computes target positions for a Master Jump (±5s / ±10s) across all visible loaded slots.
         * Respects [syncLock] offsets when locked, or shifts each slot independently by [deltaMs].
         */
        fun computeMasterJumpTargets(
            syncLock: SyncLockState,
            visibleLoadedSlots: List<Int>,
            currentPositionsMs: Map<Int, Long>,
            durationsMs: Map<Int, Long>,
            deltaMs: Long
        ): Map<Int, Long> {
            if (visibleLoadedSlots.isEmpty()) return emptyMap()
            if (syncLock.isLocked) {
                val anchorDur = durationsMs[syncLock.anchorSlotIndex] ?: 0L
                val anchorNow = currentPositionsMs[syncLock.anchorSlotIndex] ?: 0L
                val nextAnchor = clampPosition(anchorNow + deltaMs, anchorDur)
                val lockedTargets = syncLock.computeSyncedTargets(nextAnchor, durationsMs).toMutableMap()
                // Any visible loaded slot outside the lock still receives the relative jump.
                for (slotIdx in visibleLoadedSlots) {
                    if (!lockedTargets.containsKey(slotIdx)) {
                        val pos = currentPositionsMs[slotIdx] ?: 0L
                        lockedTargets[slotIdx] = clampPosition(pos + deltaMs, durationsMs[slotIdx] ?: 0L)
                    }
                }
                return lockedTargets
            }
            return visibleLoadedSlots.associateWith { slotIdx ->
                val pos = currentPositionsMs[slotIdx] ?: 0L
                clampPosition(pos + deltaMs, durationsMs[slotIdx] ?: 0L)
            }
        }

        /**
         * Computes target positions for a Master SeekBar scrub to [masterTargetMs].
         * In sync-locked mode, [masterTargetMs] is the anchor timestamp and all locked slots
         * follow with their offsets; otherwise every visible slot seeks directly to [masterTargetMs].
         */
        fun computeMasterScrubTargets(
            syncLock: SyncLockState,
            visibleLoadedSlots: List<Int>,
            masterTargetMs: Long,
            durationsMs: Map<Int, Long>
        ): Map<Int, Long> {
            if (visibleLoadedSlots.isEmpty()) return emptyMap()
            if (syncLock.isLocked) {
                val lockedTargets = syncLock.computeSyncedTargets(masterTargetMs, durationsMs).toMutableMap()
                for (slotIdx in visibleLoadedSlots) {
                    if (!lockedTargets.containsKey(slotIdx)) {
                        lockedTargets[slotIdx] = clampPosition(masterTargetMs, durationsMs[slotIdx] ?: 0L)
                    }
                }
                return lockedTargets
            }
            return visibleLoadedSlots.associateWith { slotIdx ->
                clampPosition(masterTargetMs, durationsMs[slotIdx] ?: 0L)
            }
        }

        fun clampPosition(positionMs: Long, durationMs: Long): Long {
            return if (durationMs > 0L) {
                positionMs.coerceIn(0L, durationMs)
            } else {
                positionMs.coerceAtLeast(0L)
            }
        }

        fun formatOffsetMs(offsetMs: Long): String {
            if (offsetMs == 0L) return "0.0s"
            val sign = if (offsetMs > 0L) "+" else "-"
            val seconds = abs(offsetMs) / 1000.0
            return String.format(Locale.US, "%s%.1fs", sign, seconds)
        }
    }
}
