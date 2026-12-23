package dev.lexix.multigridplay

import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.SyncLockState
import dev.lexix.multigridplay.player.VolumeBoostAudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncAndAudioFeaturesTest {

    // region Feature #12 — Audio Solo

    @Test
    fun audioSoloSilencesOtherSlotsAndRestoresExactPreviousLevelsOnToggleOff() {
        var state = MultiPlayerState()
            .withLayoutMode(LayoutMode.TRIPLE_VERTICAL)
            .assignSingle(0, "content://v0", "v0.mp4")
            .assignSingle(1, "content://v1", "v1.mp4")
            .assignSingle(2, "content://v2", "v2.mp4")
            .setVolume(0, 0.45f)
            .setVolume(1, 1.60f)
            .toggleMute(2)

        state = state.toggleAudioSolo(1)
        assertEquals(1, state.audioSoloSlotIndex)
        assertEquals(0f, state.effectiveVolumeForSlot(0), 0.001f)
        assertEquals(1.60f, state.effectiveVolumeForSlot(1), 0.001f)
        assertEquals(0f, state.effectiveVolumeForSlot(2), 0.001f)
        assertTrue(state.isSilencedByAudioSolo(0))
        assertFalse(state.isSilencedByAudioSolo(1))

        // Toggling Audio Solo off restores slot 0 (0.45f) and keeps slot 2 muted as before
        state = state.toggleAudioSolo(1)
        assertNull(state.audioSoloSlotIndex)
        assertEquals(0.45f, state.effectiveVolumeForSlot(0), 0.001f)
        assertEquals(1.60f, state.effectiveVolumeForSlot(1), 0.001f)
        assertEquals(0f, state.effectiveVolumeForSlot(2), 0.001f)
        assertTrue(state.slots[2].isMuted)
    }

    @Test
    fun audioSoloUnmutesTargetIfMutedAndFollowsSwapAndClear() {
        var state = MultiPlayerState()
            .withLayoutMode(LayoutMode.QUAD)
            .assignSingle(0, "content://v0", "v0.mp4")
            .assignSingle(2, "content://v2", "v2.mp4")
            .setVolume(2, 1.4f)
            .toggleMute(2)

        // Enabling Audio Solo on muted slot 2 automatically restores its previous volume
        state = state.toggleAudioSolo(2)
        assertEquals(2, state.audioSoloSlotIndex)
        assertFalse(state.slots[2].isMuted)
        assertEquals(1.4f, state.effectiveVolumeForSlot(2), 0.001f)
        assertEquals(0f, state.effectiveVolumeForSlot(0), 0.001f)

        // Swapping slot 2 with slot 0 moves Audio Solo focus to slot 0
        state = state.swapSlots(2, 0)
        assertEquals(0, state.audioSoloSlotIndex)
        assertEquals(1.4f, state.effectiveVolumeForSlot(0), 0.001f)
        assertEquals(0f, state.effectiveVolumeForSlot(2), 0.001f)

        // Clearing the Audio Solo slot clears Audio Solo so remaining slots regain sound
        state = state.clearSlot(0)
        assertNull(state.audioSoloSlotIndex)
        assertEquals(1.0f, state.effectiveVolumeForSlot(2), 0.001f)
    }

    @Test
    fun adjustingAnotherSlotsVolumeOrHidingAudioSoloSlotExitsAudioSolo() {
        var state = MultiPlayerState()
            .withLayoutMode(LayoutMode.QUAD)
            .assignSingle(0, "content://v0", "v0.mp4")
            .assignSingle(3, "content://v3", "v3.mp4")
            .toggleAudioSolo(3)
        assertEquals(3, state.audioSoloSlotIndex)

        // Shrinking layout hides slot 3, so Audio Solo automatically releases
        val dual = state.withLayoutMode(LayoutMode.DUAL_VERTICAL)
        assertNull(dual.audioSoloSlotIndex)
        assertEquals(1.0f, dual.effectiveVolumeForSlot(0), 0.001f)

        // Dragging another slot's volume above 0 releases Audio Solo immediately
        val dragged = state.setVolume(0, 0.8f)
        assertNull(dragged.audioSoloSlotIndex)
        assertEquals(0.8f, dragged.effectiveVolumeForSlot(0), 0.001f)
        assertEquals(1.0f, dragged.effectiveVolumeForSlot(3), 0.001f)
    }

    // endregion

    // region Feature #13 — Volume Boost (100%–200%)

    @Test
    fun volumeBoostGainCurveAndSoftLimiterStayWithinSafePcmBounds() {
        // <= 100% must stay 1.0x pass-through
        assertEquals(1.0f, VolumeBoostAudioProcessor.boostGainForVolume(0.0f), 0.001f)
        assertEquals(1.0f, VolumeBoostAudioProcessor.boostGainForVolume(0.5f), 0.001f)
        assertEquals(1.0f, VolumeBoostAudioProcessor.boostGainForVolume(1.0f), 0.001f)

        // 150% -> 2.5x, 200% -> 4.0x (+12 dB)
        assertEquals(2.5f, VolumeBoostAudioProcessor.boostGainForVolume(1.5f), 0.001f)
        assertEquals(4.0f, VolumeBoostAudioProcessor.boostGainForVolume(2.0f), 0.001f)
        assertEquals(4.0f, VolumeBoostAudioProcessor.boostGainForVolume(5.0f), 0.001f)

        // Quiet speech signal boosted linearly without compression below 0.85 knee
        val quietBoosted = VolumeBoostAudioProcessor.applyGainSoftLimit(0.15f, 4.0f)
        assertEquals(0.60f, quietBoosted, 0.001f)

        // Loud peak smoothly compressed and strictly bounded within [-1.0, 1.0]
        val hotPositive = VolumeBoostAudioProcessor.applyGainSoftLimit(0.95f, 4.0f)
        val hotNegative = VolumeBoostAudioProcessor.applyGainSoftLimit(-0.95f, 4.0f)
        assertTrue(hotPositive in 0.85f..1.0f)
        assertTrue(hotNegative in -1.0f..-0.85f)
        assertEquals(hotPositive, -hotNegative, 0.0001f)

        // Non-finite guard
        assertEquals(0f, VolumeBoostAudioProcessor.applyGainSoftLimit(Float.NaN, 4.0f), 0.0001f)
    }

    // endregion

    // region Features #18 & #19 — Master Seek & Multi-Cam Reference Offset Lock

    @Test
    fun masterJumpAndScrubUnlockedShiftAndClampEachVisibleSlot() {
        val unlocked = SyncLockState()
        val visible = listOf(0, 1)
        val positions = mapOf(0 to 12_000L, 1 to 3_000L)
        val durations = mapOf(0 to 60_000L, 1 to 20_000L)

        val forward5 = SyncLockState.computeMasterJumpTargets(unlocked, visible, positions, durations, 5_000L)
        assertEquals(17_000L, forward5[0])
        assertEquals(8_000L, forward5[1])

        val back10 = SyncLockState.computeMasterJumpTargets(unlocked, visible, positions, durations, -10_000L)
        assertEquals(2_000L, back10[0])
        assertEquals(0L, back10[1])

        val scrub30 = SyncLockState.computeMasterScrubTargets(unlocked, visible, 30_000L, durations)
        assertEquals(30_000L, scrub30[0])
        assertEquals(20_000L, scrub30[1]) // clamped to shorter clip's duration
    }

    @Test
    fun multiCamOffsetLockCapturesOffsetsMaintainsSyncOnScrubJumpSlotSeekAndRestart() {
        // Requires >= 2 loaded slots
        val singleSlot = SyncLockState.captureFromPositions(listOf(0), mapOf(0 to 5_000L))
        assertFalse(singleSlot.isLocked)

        // Slot 0 at 12s (anchor), Slot 1 at 7s (-5s), Slot 2 at 15s (+3s)
        val lock = SyncLockState.captureFromPositions(
            visibleLoadedSlots = listOf(0, 1, 2),
            positionsMs = mapOf(0 to 12_000L, 1 to 7_000L, 2 to 15_000L)
        )
        assertTrue(lock.isLocked)
        assertEquals(0, lock.anchorSlotIndex)
        assertEquals(0L, lock.offsetForSlot(0))
        assertEquals(-5_000L, lock.offsetForSlot(1))
        assertEquals(3_000L, lock.offsetForSlot(2))
        assertEquals("-5.0s", SyncLockState.formatOffsetMs(lock.offsetForSlot(1)))
        assertEquals("+3.0s", SyncLockState.formatOffsetMs(lock.offsetForSlot(2)))

        val durations = mapOf(0 to 60_000L, 1 to 50_000L, 2 to 65_000L)

        // Synced restart starts anchor at 5s so Slot 0=5s, Slot 1=0s, Slot 2=8s (exact delta preserved!)
        val startAnchor = lock.computeSyncedStartAnchorMs()
        assertEquals(5_000L, startAnchor)
        val startTargets = lock.computeSyncedTargets(startAnchor, durations)
        assertEquals(5_000L, startTargets[0])
        assertEquals(0L, startTargets[1])
        assertEquals(8_000L, startTargets[2])

        // Scrubbing Slot 1 directly to 20s implies anchor=25s and Slot 2=28s
        val fromSlot1 = lock.computeTargetsFromSlotSeek(1, 20_000L, durations)
        assertEquals(25_000L, fromSlot1[0])
        assertEquals(20_000L, fromSlot1[1])
        assertEquals(28_000L, fromSlot1[2])

        // Master +10s jump from anchor=12s moves to anchor=22s, Slot 1=17s, Slot 2=25s
        val jump10 = SyncLockState.computeMasterJumpTargets(
            syncLock = lock,
            visibleLoadedSlots = listOf(0, 1, 2),
            currentPositionsMs = mapOf(0 to 12_000L, 1 to 7_000L, 2 to 15_000L),
            durationsMs = durations,
            deltaMs = 10_000L
        )
        assertEquals(22_000L, jump10[0])
        assertEquals(17_000L, jump10[1])
        assertEquals(25_000L, jump10[2])
    }

    @Test
    fun multiCamOffsetLockHandlesFineTuneSwapDriftAndAnchorRemovalRebasing() {
        var lock = SyncLockState.captureFromPositions(
            visibleLoadedSlots = listOf(0, 1, 2),
            positionsMs = mapOf(0 to 10_000L, 1 to 8_000L, 2 to 14_000L)
        )

        // Fine-tune Slot 1 by +200ms: -2000ms -> -1800ms
        lock = lock.withAdjustedOffset(1, 200L)
        assertEquals(-1_800L, lock.offsetForSlot(1))

        // Drift detection: Slot 1 drifted by 900ms, Slot 2 within tolerance
        val drifted = lock.computeDriftedSlots(
            currentPositionsMs = mapOf(0 to 20_000L, 1 to 17_300L, 2 to 24_100L),
            durationsMs = mapOf(0 to 60_000L, 1 to 60_000L, 2 to 60_000L),
            toleranceMs = 500L
        )
        assertEquals(mapOf(1 to 18_200L), drifted)

        // Swap Slot 0 and Slot 2: anchor moves to Slot 2, Slot 0 now has +4000ms
        val swapped = lock.swapSlots(0, 2)
        assertEquals(2, swapped.anchorSlotIndex)
        assertEquals(0L, swapped.offsetForSlot(2))
        assertEquals(4_000L, swapped.offsetForSlot(0))
        assertEquals(-1_800L, swapped.offsetForSlot(1))

        // Removing anchor (Slot 2) rebases onto lowest remaining slot (Slot 0)
        // Old offsets relative to old anchor: Slot 0 = +4000, Slot 1 = -1800
        // New offset of Slot 1 relative to Slot 0 = -1800 - 4000 = -5800ms
        val rebased = swapped.withoutSlot(2)
        assertTrue(rebased.isLocked)
        assertEquals(0, rebased.anchorSlotIndex)
        assertEquals(0L, rebased.offsetForSlot(0))
        assertEquals(-5_800L, rebased.offsetForSlot(1))

        // Removing another slot drops below 2 -> unlocks cleanly
        val unlocked = rebased.withoutSlot(1)
        assertFalse(unlocked.isLocked)
        assertTrue(unlocked.offsetsMs.isEmpty())
    }

    // endregion
}
