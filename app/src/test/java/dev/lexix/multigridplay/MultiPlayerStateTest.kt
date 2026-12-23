package dev.lexix.multigridplay

import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.SlotState
import dev.lexix.multigridplay.model.SplitRatios
import dev.lexix.multigridplay.model.SubtitleMimeResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiPlayerStateTest {

    @Test
    fun defaultStateIsDualVerticalWithFourEmptyLoopingSlots() {
        val state = MultiPlayerState()
        assertEquals(LayoutMode.DUAL_VERTICAL, state.layoutMode)
        assertEquals(listOf(0, 1), state.visibleSlotIndices())
        assertEquals((2 until MultiPlayerState.MAX_SLOTS).toList(), state.hiddenSlotIndices())
        assertTrue(state.slots.all { !it.hasMedia && it.isLooping && it.effectiveVolume == 1.0f })
    }

    @Test
    fun downsizingLayoutFromQuadToDualPausesHiddenSlotsButPreservesMedia() {
        var state = MultiPlayerState().withLayoutMode(LayoutMode.QUAD)
        for (i in 0..3) {
            state = state.assignSingle(i, "content://video/$i", "clip_$i.mp4")
        }
        assertTrue((0..3).all { state.slots[it].isPlaying })

        val dual = state.withLayoutMode(LayoutMode.DUAL_VERTICAL)
        assertEquals(listOf(0, 1), dual.visibleSlotIndices())
        assertTrue(dual.slots[0].isPlaying)
        assertTrue(dual.slots[1].isPlaying)
        assertFalse(dual.slots[2].isPlaying)
        assertFalse(dual.slots[3].isPlaying)
        assertTrue(dual.slots[2].hasMedia)
        assertTrue(dual.slots[3].hasMedia)
    }

    @Test
    fun downsizingQuadToTriplePausesFourthSlotOnly() {
        var state = MultiPlayerState().withLayoutMode(LayoutMode.QUAD)
        for (i in 0..3) {
            state = state.assignSingle(i, "content://v/$i", "v$i.mp4")
        }

        val triple = state.withLayoutMode(LayoutMode.TRIPLE_FOCUS_LEFT)
        assertEquals(listOf(0, 1, 2), triple.visibleSlotIndices())
        assertTrue(triple.slots[0].isPlaying)
        assertTrue(triple.slots[1].isPlaying)
        assertTrue(triple.slots[2].isPlaying)
        assertFalse(triple.slots[3].isPlaying)
        assertTrue(triple.slots[3].hasMedia)
    }

    @Test
    fun asymmetricLayoutsCycleAndAdaptToOrientation() {
        val triplePortrait = MultiPlayerState().withLayoutMode(LayoutMode.TRIPLE_VERTICAL)
        val focusTop = triplePortrait.cycleLayoutVariant(preferHorizontal = false)
        assertEquals(LayoutMode.TRIPLE_FOCUS_TOP, focusTop.layoutMode)
        assertTrue(focusTop.layoutMode.isAsymmetricFocus)
        assertEquals(LayoutMode.TRIPLE_FOCUS_LEFT, focusTop.adaptOrientation(isLandscape = true).layoutMode)

        val quad = MultiPlayerState().withLayoutMode(LayoutMode.QUAD)
        val quadFocusLeft = quad.cycleLayoutVariant(preferHorizontal = true)
        assertEquals(LayoutMode.QUAD_FOCUS_LEFT, quadFocusLeft.layoutMode)
        assertEquals(LayoutMode.QUAD_FOCUS_TOP, quadFocusLeft.adaptOrientation(isLandscape = false).layoutMode)
        assertEquals(LayoutMode.QUAD, quadFocusLeft.cycleLayoutVariant(preferHorizontal = true).layoutMode)
    }

    @Test
    fun splitRatiosClampBoundsMaintainTripleGapAndResetCleanly() {
        var ratios = SplitRatios()
        ratios = ratios.withDualRatio(0.95f)
        assertEquals(SplitRatios.MAX_SPLIT, ratios.dualRatio, 0.001f)
        ratios = ratios.withDualRatio(0.05f)
        assertEquals(SplitRatios.MIN_SPLIT, ratios.dualRatio, 0.001f)

        ratios = ratios.withFocusMainRatio(0.10f)
        assertEquals(SplitRatios.MIN_FOCUS_MAIN, ratios.focusMainRatio, 0.001f)

        // Triple dividers must keep at least 15% separation
        ratios = SplitRatios().withTripleFirstRatio(0.60f)
        assertEquals(SplitRatios.DEFAULT_TWO_THIRDS - SplitRatios.MIN_TRIPLE_GAP, ratios.tripleFirstRatio, 0.001f)
        ratios = ratios.withTripleSecondRatio(0.40f)
        assertTrue(ratios.tripleSecondRatio >= ratios.tripleFirstRatio + SplitRatios.MIN_TRIPLE_GAP - 0.001f)

        val reset = ratios.resetForMode(LayoutMode.TRIPLE_VERTICAL)
        assertEquals(SplitRatios.DEFAULT_THIRD, reset.tripleFirstRatio, 0.001f)
        assertEquals(SplitRatios.DEFAULT_TWO_THIRDS, reset.tripleSecondRatio, 0.001f)
    }

    @Test
    fun swapSlotsExchangesMediaVolumeSpeedAndSubtitlesCleanly() {
        var state = MultiPlayerState()
            .withLayoutMode(LayoutMode.QUAD_FOCUS_TOP)
            .assignSingle(0, "content://v0", "main.mp4")
            .setVolume(0, 0.4f)
            .setExternalSubtitle(0, "content://sub0.srt", "sub0.srt")
            .assignSingle(2, "content://v2", "angle2.mp4")
            .cycleSpeed(2)

        state = state.startSwap(0)
        assertEquals(0, state.swapSourceSlotIndex)

        state = state.swapSlots(0, 2)
        assertNull(state.swapSourceSlotIndex)
        assertEquals("content://v2", state.slots[0].uriString)
        assertEquals("angle2.mp4", state.slots[0].displayName)
        assertEquals(1.25f, state.slots[0].speed, 0.001f)
        assertEquals(0, state.slots[0].index)

        assertEquals("content://v0", state.slots[2].uriString)
        assertEquals("main.mp4", state.slots[2].displayName)
        assertEquals(0.4f, state.slots[2].effectiveVolume, 0.001f)
        assertEquals("content://sub0.srt", state.slots[2].externalSubtitleUri)
        assertTrue(state.slots[2].subtitlesEnabled)
        assertEquals(2, state.slots[2].index)
    }

    @Test
    fun subtitleMimeResolverHandlesSrtVttAssTtmlAndFallback() {
        assertEquals(SubtitleMimeResolver.MIME_SUBRIP, SubtitleMimeResolver.resolveMimeType("family_trip.SRT"))
        assertEquals(SubtitleMimeResolver.MIME_VTT, SubtitleMimeResolver.resolveMimeType("captions.vtt"))
        assertEquals(SubtitleMimeResolver.MIME_SSA, SubtitleMimeResolver.resolveMimeType("styled.ass"))
        assertEquals(SubtitleMimeResolver.MIME_SSA, SubtitleMimeResolver.resolveMimeType("legacy.ssa"))
        assertEquals(SubtitleMimeResolver.MIME_TTML, SubtitleMimeResolver.resolveMimeType("timed.ttml"))
        assertEquals(SubtitleMimeResolver.MIME_SUBRIP, SubtitleMimeResolver.resolveMimeType("unknown_file"))
    }

    @Test
    fun soloMaximizeShowsSingleSlotAndRestoresPreviousQuadLayout() {
        var state = MultiPlayerState().withLayoutMode(LayoutMode.QUAD)
        for (i in 0..3) {
            state = state.assignSingle(i, "content://video/$i", "v$i.mp4")
        }

        val solo = state.toggleSolo(2)
        assertEquals(2, solo.soloSlotIndex)
        assertEquals(listOf(2), solo.visibleSlotIndices())
        assertTrue(solo.slots[2].isPlaying)
        assertFalse(solo.slots[0].isPlaying)
        assertFalse(solo.slots[1].isPlaying)
        assertFalse(solo.slots[3].isPlaying)

        val restored = solo.toggleSolo(2)
        assertNull(restored.soloSlotIndex)
        assertEquals(LayoutMode.QUAD, restored.layoutMode)
        assertEquals(listOf(0, 1, 2, 3), restored.visibleSlotIndices())
    }

    @Test
    fun assignMultipleAutoExpandsLayoutAndFillsEmptySlots() {
        val single = MultiPlayerState().withLayoutMode(LayoutMode.SINGLE)
        val twoPicked = single.assignMultiple(
            listOf("content://a" to "a.mp4", "content://b" to "b.mp4"),
            preferHorizontal = true
        )
        assertEquals(LayoutMode.DUAL_HORIZONTAL, twoPicked.layoutMode)
        assertEquals("a.mp4", twoPicked.slots[0].displayName)
        assertEquals("b.mp4", twoPicked.slots[1].displayName)
        assertTrue(twoPicked.slots[0].isPlaying && twoPicked.slots[1].isPlaying)

        val threePickedLandscape = single.assignMultiple(
            listOf(
                "content://1" to "1.mp4",
                "content://2" to "2.mp4",
                "content://3" to "3.mp4"
            ),
            preferHorizontal = true
        )
        assertEquals(LayoutMode.TRIPLE_HORIZONTAL, threePickedLandscape.layoutMode)
        assertEquals(listOf(0, 1, 2), threePickedLandscape.visibleSlotIndices())

        val fourPicked = single.assignMultiple(
            listOf(
                "content://1" to "1.mp4",
                "content://2" to "2.mp4",
                "content://3" to "3.mp4",
                "content://4" to "4.mp4"
            )
        )
        assertEquals(LayoutMode.QUAD, fourPicked.layoutMode)
        assertEquals(listOf(0, 1, 2, 3), fourPicked.visibleSlotIndices())
        assertTrue((0..3).all { fourPicked.slots[it].hasMedia && fourPicked.slots[it].isPlaying })
    }

    @Test
    fun volumeClampingAndMuteRestorePreviousNonZeroVolume() {
        var state = MultiPlayerState().assignSingle(0, "content://a", "a.mp4")
        state = state.setVolume(0, 0.65f)
        assertEquals(0.65f, state.slots[0].effectiveVolume, 0.001f)
        assertFalse(state.slots[0].isMuted)

        state = state.toggleMute(0)
        assertTrue(state.slots[0].isMuted)
        assertEquals(0f, state.slots[0].effectiveVolume, 0.001f)

        state = state.toggleMute(0)
        assertFalse(state.slots[0].isMuted)
        assertEquals(0.65f, state.slots[0].effectiveVolume, 0.001f)

        state = state.setVolume(0, 1.8f)
        assertEquals(1.8f, state.slots[0].effectiveVolume, 0.001f)
        assertTrue(state.slots[0].isBoosted)
        assertEquals(180, state.slots[0].volumePercent)

        state = state.setVolume(0, 2.7f)
        assertEquals(SlotState.MAX_VOLUME, state.slots[0].effectiveVolume, 0.001f)
        assertEquals(200, state.slots[0].volumePercent)

        state = state.setVolume(0, -0.5f)
        assertTrue(state.slots[0].isMuted)
        assertEquals(0f, state.slots[0].effectiveVolume, 0.001f)
        assertFalse(state.slots[0].isBoosted)
    }

    @Test
    fun speedCyclingAndFormattingCoverAllSteps() {
        var state = MultiPlayerState()
        assertEquals("1x", SlotState.formatSpeed(state.slots[0].speed))

        state = state.cycleSpeed(0)
        assertEquals(1.25f, state.slots[0].speed, 0.001f)
        assertEquals("1.25x", SlotState.formatSpeed(state.slots[0].speed))

        state = state.cycleSpeed(0)
        assertEquals(1.5f, state.slots[0].speed, 0.001f)
        assertEquals("1.5x", SlotState.formatSpeed(state.slots[0].speed))

        state = state.cycleSpeed(0)
        assertEquals(2.0f, state.slots[0].speed, 0.001f)
        assertEquals("2x", SlotState.formatSpeed(state.slots[0].speed))

        state = state.cycleSpeed(0)
        assertEquals(0.5f, state.slots[0].speed, 0.001f)
        assertEquals("0.5x", SlotState.formatSpeed(state.slots[0].speed))

        state = state.cycleSpeed(0)
        assertEquals(1.0f, state.slots[0].speed, 0.001f)
    }

    @Test
    fun formatTimeMsHandlesNegativeZeroMinutesAndHours() {
        assertEquals("00:00", MultiPlayerState.formatTimeMs(-5000L))
        assertEquals("00:00", MultiPlayerState.formatTimeMs(0L))
        assertEquals("00:09", MultiPlayerState.formatTimeMs(9_000L))
        assertEquals("04:35", MultiPlayerState.formatTimeMs(275_000L))
        assertEquals("1:02:03", MultiPlayerState.formatTimeMs(3_723_000L))
    }

    @Test
    fun clearSlotResetsSubtitleAndExitsSoloAndSwap() {
        var state = MultiPlayerState()
            .withLayoutMode(LayoutMode.QUAD)
            .assignSingle(1, "content://v1", "v1.mp4")
            .setExternalSubtitle(1, "content://s1.srt", "s1.srt")
            .toggleSolo(1)
        assertEquals(1, state.soloSlotIndex)

        state = state.clearSlot(1)
        assertNull(state.soloSlotIndex)
        assertFalse(state.slots[1].hasMedia)
        assertNull(state.slots[1].externalSubtitleUri)
        assertFalse(state.slots[1].subtitlesEnabled)
    }
}
