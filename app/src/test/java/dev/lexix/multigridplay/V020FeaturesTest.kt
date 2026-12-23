package dev.lexix.multigridplay

import dev.lexix.multigridplay.data.ResumePositionCodec
import dev.lexix.multigridplay.data.WorkspacePresetCodec
import dev.lexix.multigridplay.model.CollageExportLayout
import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.SlotState
import dev.lexix.multigridplay.model.SplitRatios
import dev.lexix.multigridplay.model.SyncLockState
import dev.lexix.multigridplay.model.VideoTransformState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V020FeaturesTest {

    @Test
    fun videoTransformClampsZoomPanAndCyclesRotationAndFlips() {
        var t = VideoTransformState()
        assertFalse(t.isTransformed)

        // Zoom to 2x on 400x200 surface: max panX=200, max panY=100
        t = t.withZoomAndPan(rawScale = 2.0f, rawPanX = 500f, rawPanY = -300f, viewWidth = 400f, viewHeight = 200f)
        assertEquals(2.0f, t.zoomScale, 0.001f)
        assertEquals(200f, t.panX, 0.001f)
        assertEquals(-100f, t.panY, 0.001f)
        assertTrue(t.isZoomed)

        // Zoom out to <= 1.01 resets pan cleanly to 0
        t = t.withZoomAndPan(0.8f, 50f, 50f, 400f, 200f)
        assertEquals(1.0f, t.zoomScale, 0.001f)
        assertEquals(0f, t.panX, 0.001f)
        assertEquals(0f, t.panY, 0.001f)

        // Rotate 90 four times returns to 0
        t = t.rotate90().rotate90().rotate90()
        assertEquals(270, t.rotationDegrees)
        t = t.rotate90()
        assertEquals(0, t.rotationDegrees)

        t = t.toggleFlipHorizontal().toggleFlipVertical()
        assertTrue(t.flipHorizontal && t.flipVertical && t.isTransformed)
        assertFalse(t.resetAll().isTransformed)
    }

    @Test
    fun sixAndNineSlotGridsExpandAdaptOrientationAndPauseHiddenSlots() {
        val sixItems = (1..6).map { "content://v/$it" to "v$it.mp4" }
        val sixState = MultiPlayerState().assignMultiple(sixItems, preferHorizontal = false)
        assertEquals(LayoutMode.SIX_PORTRAIT, sixState.layoutMode)
        assertEquals((0..5).toList(), sixState.visibleSlotIndices())
        assertTrue((0..5).all { sixState.slots[it].hasMedia && sixState.slots[it].isPlaying })

        val sixLand = sixState.adaptOrientation(isLandscape = true)
        assertEquals(LayoutMode.SIX_LANDSCAPE, sixLand.layoutMode)
        assertEquals(LayoutMode.SIX_PORTRAIT, sixLand.cycleLayoutVariant(false).layoutMode)

        val nineItems = (1..9).map { "content://n/$it" to "n$it.mp4" }
        val nineState = MultiPlayerState().assignMultiple(nineItems, preferHorizontal = true)
        assertEquals(LayoutMode.NINE, nineState.layoutMode)
        assertEquals((0..8).toList(), nineState.visibleSlotIndices())
        assertTrue(nineState.slots.all { it.hasMedia && it.isPlaying })

        val shrunkToSix = nineState.withLayoutMode(LayoutMode.SIX_LANDSCAPE)
        assertTrue((0..5).all { shrunkToSix.slots[it].isPlaying })
        assertTrue((6..8).all { !shrunkToSix.slots[it].isPlaying && shrunkToSix.slots[it].hasMedia })
    }

    @Test
    fun masterVolumeAndMasterMuteScaleAllSlotsAndRestoreCleanly() {
        var state = MultiPlayerState()
            .assignSingle(0, "content://a", "a.mp4")
            .assignSingle(1, "content://b", "b.mp4")
            .setVolume(0, 0.8f)
            .setVolume(1, 2.0f)

        state = state.setMasterVolume(0.5f)
        assertEquals(50, state.masterVolumePercent)
        assertEquals(0.4f, state.effectiveVolumeForSlot(0), 0.001f)
        assertEquals(1.0f, state.effectiveVolumeForSlot(1), 0.001f)

        state = state.toggleMasterMute()
        assertTrue(state.isMasterMuted)
        assertEquals(0f, state.effectiveVolumeForSlot(0), 0.001f)
        assertEquals(0f, state.effectiveVolumeForSlot(1), 0.001f)

        state = state.toggleMasterMute()
        assertFalse(state.isMasterMuted)
        assertEquals(0.4f, state.effectiveVolumeForSlot(0), 0.001f)
        assertEquals(1.0f, state.effectiveVolumeForSlot(1), 0.001f)
    }

    @Test
    fun audioDelayClampingAbLoopCycleGlobalSpeedAndTouchLockWorkAsExpected() {
        var state = MultiPlayerState()
            .assignSingle(0, "content://a", "a.mp4")
            .assignSingle(1, "content://b", "b.mp4")

        // Audio delay (#15)
        state = state.nudgeSlotAudioDelay(0, 150L).nudgeSlotAudioDelay(0, 100L)
        assertEquals(250L, state.slots[0].audioDelayMs)
        assertEquals("+250ms", SlotState.formatAudioDelayMs(state.slots[0].audioDelayMs))
        state = state.setSlotAudioDelay(0, -9_000L)
        assertEquals(-SlotState.MAX_AUDIO_DELAY_MS, state.slots[0].audioDelayMs)

        // A-B loop 3-state cycle (#21) including reverse B < A auto-swap
        state = state.cycleAbLoop(0, 12_000L, 60_000L)
        assertTrue(state.slots[0].hasAbStartOnly)
        assertEquals(12_000L, state.slots[0].abLoopStartMs)
        state = state.cycleAbLoop(0, 5_000L, 60_000L)
        assertTrue(state.slots[0].hasAbLoop)
        assertEquals(5_000L, state.slots[0].abLoopStartMs)
        assertEquals(12_000L, state.slots[0].abLoopEndMs)
        state = state.cycleAbLoop(0, 8_000L, 60_000L)
        assertFalse(state.slots[0].hasAbLoop)
        assertNull(state.slots[0].abLoopStartMs)

        // Global speed sync (#22)
        state = state.cycleSpeed(0) // slot 0 = 1.25x, slot 1 = 1.0x
        assertEquals("~", state.currentGlobalSpeedLabel())
        state = state.cycleAllVisibleSpeed() // unifies both to 1.25x
        assertEquals("1.25x", state.currentGlobalSpeedLabel())
        assertEquals(1.25f, state.slots[1].speed, 0.001f)
        state = state.cycleAllVisibleSpeed() // advances both to 1.5x
        assertEquals("1.5x", state.currentGlobalSpeedLabel())

        // Touch lock (#23) & Background audio (#32)
        state = state.toggleControls(0).withTouchLocked(true).withBackgroundAudioEnabled(true)
        assertTrue(state.isTouchLocked)
        assertFalse(state.slots[0].controlsVisible)
        assertTrue(state.isBackgroundAudioEnabled)
    }

    @Test
    fun perSlotPlaylistSupportsQueueAdvanceWrapShuffleAndRemoval() {
        var state = MultiPlayerState()
            .assignSingle(0, "content://p1", "p1.mp4")
            .addToSlotPlaylist(0, listOf("content://p2" to "p2.mp4", "content://p3" to "p3.mp4"))

        assertTrue(state.slots[0].hasPlaylist)
        assertEquals(3, state.slots[0].playlist.size)
        assertEquals(0, state.slots[0].playlistIndex)

        state = state.advanceSlotPlaylist(0)
        assertEquals(1, state.slots[0].playlistIndex)
        assertEquals("p2.mp4", state.slots[0].displayName)

        // Advance to index 2 then wrap around to 0 when looping is true
        state = state.advanceSlotPlaylist(0).advanceSlotPlaylist(0)
        assertEquals(0, state.slots[0].playlistIndex)
        assertEquals("p1.mp4", state.slots[0].displayName)

        // Shuffle uses deterministic provider
        state = state.toggleSlotShuffle(0)
        state = state.advanceSlotPlaylist(0) { _, _ -> 2 }
        assertEquals(2, state.slots[0].playlistIndex)
        assertEquals("p3.mp4", state.slots[0].displayName)

        // Previous wraps backwards cleanly
        state = state.previousSlotPlaylist(0)
        assertEquals(1, state.slots[0].playlistIndex)

        // Removing active entry advances cleanly to next remaining entry
        state = state.removePlaylistEntry(0, 1)
        assertEquals(2, state.slots[0].playlist.size)
        assertEquals("p3.mp4", state.slots[0].displayName)
    }

    @Test
    fun resumePositionCodecPersistsValidPositionsClearsNearEndAndRoundTrips() {
        val map = LinkedHashMap<String, Long>()
        val tooEarly = ResumePositionCodec.updateMap(map, "content://a", 1_500L, 60_000L)
        assertTrue(tooEarly.isEmpty())

        val saved = ResumePositionCodec.updateMap(map, "content://a", 24_500L, 60_000L)
        assertEquals(24_500L, saved["content://a"])

        val encoded = ResumePositionCodec.encode(saved)
        val decoded = ResumePositionCodec.decode(encoded)
        assertEquals(24_500L, decoded["content://a"])

        // Reaching within 2.5s of end clears stored resume timestamp
        val cleared = ResumePositionCodec.updateMap(decoded, "content://a", 58_500L, 60_000L)
        assertFalse(cleared.containsKey("content://a"))
    }

    @Test
    fun workspacePresetCodecRoundTripsCompleteSessionState() {
        var state = MultiPlayerState()
            .withLayoutMode(LayoutMode.TRIPLE_FOCUS_TOP)
            .withSplitRatios(SplitRatios().withFocusMainRatio(0.72f))
            .setMasterVolume(0.75f)
            .assignSingle(0, "content://cam1", "cam1.mp4")
            .addToSlotPlaylist(0, listOf("content://cam1_b" to "cam1_b.mp4"))
            .setVolume(0, 1.6f)
            .rotateSlot90(0)
            .setSlotAudioDelay(0, -200L)
            .assignSingle(1, "content://cam2", "cam2.mp4")
            .toggleAudioSolo(0)

        val sync = SyncLockState.captureFromPositions(listOf(0, 1), mapOf(0 to 15_000L, 1 to 10_000L))
        state = state.withSyncLock(sync)

        val preset = WorkspacePresetCodec.capture(
            id = "preset-1",
            name = "Concert Multi-Cam",
            savedAtMs = 1_700_000_000L,
            state = state,
            positionsMs = mapOf(0 to 15_000L, 1 to 10_000L)
        )

        val encoded = WorkspacePresetCodec.encodeList(listOf(preset))
        val decoded = WorkspacePresetCodec.decodeList(encoded)
        assertEquals(1, decoded.size)

        val (restored, positions) = WorkspacePresetCodec.restoreToState(decoded.first())
        assertEquals(LayoutMode.TRIPLE_FOCUS_TOP, restored.layoutMode)
        assertEquals(0.72f, restored.splitRatios.focusMainRatio, 0.001f)
        assertEquals(0.75f, restored.masterVolume, 0.001f)
        assertEquals(0, restored.audioSoloSlotIndex)
        assertTrue(restored.syncLock.isLocked)
        assertEquals(-5_000L, restored.syncLock.offsetForSlot(1))
        assertEquals(2, restored.slots[0].playlist.size)
        assertEquals(90, restored.slots[0].transform.rotationDegrees)
        assertEquals(-200L, restored.slots[0].audioDelayMs)
        assertEquals(15_000L, positions[0])
        assertEquals(10_000L, positions[1])
    }

    @Test
    fun collageExportLayoutProducesValidNormalizedNdcTilesForAllGridModes() {
        val dual = CollageExportLayout.computePlacements(LayoutMode.DUAL_HORIZONTAL, SplitRatios())
        assertEquals(2, dual.size)
        assertEquals(0.5f, dual[0].scaleX, 0.001f)
        assertEquals(1.0f, dual[0].scaleY, 0.001f)
        assertEquals(-0.5f, dual[0].backgroundAnchorX, 0.001f)
        assertEquals(0.5f, dual[1].backgroundAnchorX, 0.001f)
        assertEquals(0.0f, dual[0].backgroundAnchorY, 0.001f)

        val quad = CollageExportLayout.computePlacements(LayoutMode.QUAD, SplitRatios())
        assertEquals(4, quad.size)
        // Top-left tile: anchor (-0.5, +0.5); bottom-right tile: (+0.5, -0.5)
        assertEquals(-0.5f, quad[0].backgroundAnchorX, 0.001f)
        assertEquals(0.5f, quad[0].backgroundAnchorY, 0.001f)
        assertEquals(0.5f, quad[3].backgroundAnchorX, 0.001f)
        assertEquals(-0.5f, quad[3].backgroundAnchorY, 0.001f)

        val six = CollageExportLayout.computePlacements(LayoutMode.SIX_PORTRAIT, SplitRatios())
        assertEquals(6, six.size)
        val nine = CollageExportLayout.computePlacements(LayoutMode.NINE, SplitRatios())
        assertEquals(9, nine.size)
        assertTrue(nine.all { it.scaleX in 0.3f..0.4f && it.scaleY in 0.3f..0.4f })
    }
}
