package dev.lexix.multigridplay

import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.SlotState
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
        assertEquals(listOf(2, 3), state.hiddenSlotIndices())
        assertTrue(state.slots.all { !it.hasMedia && it.isLooping && it.effectiveVolume == 1.0f })
    }

    @Test
    fun downsizingLayoutFromQuadToDualPausesHiddenSlotsButPreservesMedia() {
        var state = MultiPlayerState().withLayoutMode(LayoutMode.QUAD)
        for (i in 0..3) {
            state = state.assignSingle(i, "content://video/$i", "clip_$i.mp4")
        }
        assertTrue(state.slots.all { it.isPlaying })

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

        val triple = state.withLayoutMode(LayoutMode.TRIPLE_HORIZONTAL)
        assertEquals(listOf(0, 1, 2), triple.visibleSlotIndices())
        assertTrue(triple.slots[0].isPlaying)
        assertTrue(triple.slots[1].isPlaying)
        assertTrue(triple.slots[2].isPlaying)
        assertFalse(triple.slots[3].isPlaying)
        assertTrue(triple.slots[3].hasMedia)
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
        assertEquals(listOf(3), threePickedLandscape.hiddenSlotIndices())
        assertTrue(threePickedLandscape.slots[0].isPlaying && threePickedLandscape.slots[1].isPlaying && threePickedLandscape.slots[2].isPlaying)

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
        assertTrue(fourPicked.slots.all { it.hasMedia && it.isPlaying })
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
        assertEquals(1.0f, state.slots[0].effectiveVolume, 0.001f)

        state = state.setVolume(0, -0.5f)
        assertTrue(state.slots[0].isMuted)
        assertEquals(0f, state.slots[0].effectiveVolume, 0.001f)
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
    fun flipOrientationChangesDualAndTripleModesOnly() {
        val dualV = MultiPlayerState().withLayoutMode(LayoutMode.DUAL_VERTICAL)
        assertEquals(LayoutMode.DUAL_HORIZONTAL, dualV.flipOrientation().layoutMode)
        assertEquals(LayoutMode.DUAL_VERTICAL, dualV.flipOrientation().flipOrientation().layoutMode)

        val tripleV = MultiPlayerState().withLayoutMode(LayoutMode.TRIPLE_VERTICAL)
        assertEquals(LayoutMode.TRIPLE_HORIZONTAL, tripleV.flipOrientation().layoutMode)
        assertEquals(LayoutMode.TRIPLE_VERTICAL, tripleV.flipOrientation().flipOrientation().layoutMode)

        val quad = MultiPlayerState().withLayoutMode(LayoutMode.QUAD)
        assertEquals(LayoutMode.QUAD, quad.flipOrientation().layoutMode)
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
    fun clearSlotExitsSoloWhenClearingSoloSlot() {
        var state = MultiPlayerState()
            .withLayoutMode(LayoutMode.QUAD)
            .assignSingle(1, "content://v1", "v1.mp4")
            .toggleSolo(1)
        assertEquals(1, state.soloSlotIndex)

        state = state.clearSlot(1)
        assertNull(state.soloSlotIndex)
        assertFalse(state.slots[1].hasMedia)
    }
}
