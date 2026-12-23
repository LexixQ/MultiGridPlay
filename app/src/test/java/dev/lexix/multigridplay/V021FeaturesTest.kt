package dev.lexix.multigridplay

import dev.lexix.multigridplay.data.BookmarkCodec
import dev.lexix.multigridplay.data.TimelineBookmark
import dev.lexix.multigridplay.model.AccentTheme
import dev.lexix.multigridplay.model.AppSettings
import dev.lexix.multigridplay.model.AudioDuckingEnvelope
import dev.lexix.multigridplay.model.FoldableHingeCalculator
import dev.lexix.multigridplay.model.KeyboardShortcutMapper
import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.ShortcutAction
import dev.lexix.multigridplay.model.TopBarTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V021FeaturesTest {

    @Test
    fun appSettingsAndPinnedTopBarToolsRoundTripAndToggleCleanly() {
        val defaults = AppSettings()
        assertEquals(5_000L, defaults.doubleTapSeekMs)
        assertEquals(LayoutMode.DUAL_HORIZONTAL, defaults.defaultLayoutMode(isLandscape = true))
        assertTrue(defaults.pauseOnHeadsetDisconnect)
        assertTrue(defaults.mediaButtonsEnabled)

        val toggled = defaults.togglePinnedTool(TopBarTool.COMPARE_WIPE).togglePinnedTool(TopBarTool.SYNC_LOCK)
        assertTrue(TopBarTool.COMPARE_WIPE in toggled.pinnedTopBarTools)
        assertFalse(TopBarTool.SYNC_LOCK in toggled.pinnedTopBarTools)

        val encoded = TopBarTool.encodeSet(toggled.pinnedTopBarTools)
        val decoded = TopBarTool.decodeSet(encoded)
        assertEquals(toggled.pinnedTopBarTools, decoded)
        assertEquals(AccentTheme.DYNAMIC, AccentTheme.fromId("dynamic"))
        assertEquals(AccentTheme.NOTHING_RED, AccentTheme.fromId("unknown"))
    }

    @Test
    fun audioDuckingEnvelopeDucksHoldsAndReleasesSmoothly() {
        var env = AudioDuckingEnvelope()
        assertEquals(1.0f, env.currentNonLeadMultiplier, 0.001f)

        // Speech above threshold drives fast attack down toward 0.25f
        env = env.step(leadRms = 0.20f, nowMs = 100L, deltaMs = 200L)
        assertEquals(AudioDuckingEnvelope.DUCKED_GAIN, env.currentNonLeadMultiplier, 0.001f)

        // Brief silence inside HOLD_MS stays ducked (no pumping between words)
        env = env.step(leadRms = 0.0f, nowMs = 400L, deltaMs = 100L)
        assertEquals(AudioDuckingEnvelope.DUCKED_GAIN, env.currentNonLeadMultiplier, 0.001f)

        // Once hold expires, smoothly releases back toward 1.0f
        env = env.step(leadRms = 0.0f, nowMs = 900L, deltaMs = 250L)
        assertTrue(env.currentNonLeadMultiplier > AudioDuckingEnvelope.DUCKED_GAIN && env.currentNonLeadMultiplier < 1.0f)

        env = env.step(leadRms = 0.0f, nowMs = 1_500L, deltaMs = 600L)
        assertEquals(1.0f, env.currentNonLeadMultiplier, 0.001f)
    }

    @Test
    fun audioDuckingLeadFollowsSwapClearsAndHidesCleanly() {
        var state = MultiPlayerState()
            .withLayoutMode(LayoutMode.QUAD)
            .assignSingle(0, "content://a", "a.mp4")
            .assignSingle(2, "content://c", "c.mp4")
            .toggleAudioDuckingLead(2)
        assertEquals(2, state.audioDuckingLeadSlotIndex)

        state = state.swapSlots(2, 0)
        assertEquals(0, state.audioDuckingLeadSlotIndex)

        state = state.clearSlot(0)
        assertNull(state.audioDuckingLeadSlotIndex)
    }

    @Test
    fun compareWipeModeShowsTopTwoSlotsClampsFractionAndExitsOnLayoutSwitch() {
        var state = MultiPlayerState()
            .withLayoutMode(LayoutMode.QUAD)
            .assignSingle(0, "content://a", "a.mp4")
            .assignSingle(1, "content://b", "b.mp4")
            .assignSingle(2, "content://c", "c.mp4")

        state = state.toggleCompareWipeMode()
        assertTrue(state.isCompareWipeMode)
        assertEquals(listOf(0, 1), state.visibleSlotIndices())
        assertFalse(state.slots[2].isPlaying)

        state = state.withCompareWipeFraction(0.99f)
        assertEquals(MultiPlayerState.MAX_WIPE_FRACTION, state.compareWipeFraction, 0.001f)
        state = state.withCompareWipeFraction(0.01f)
        assertEquals(MultiPlayerState.MIN_WIPE_FRACTION, state.compareWipeFraction, 0.001f)

        val quadAgain = state.withLayoutMode(LayoutMode.QUAD)
        assertFalse(quadAgain.isCompareWipeMode)
    }

    @Test
    fun bookmarkCodecRoundTripsMultiSlotTimestamps() {
        val list = listOf(
            TimelineBookmark("b1", "Chorus\tDrop", 1000L, mapOf(0 to 42_000L, 1 to 37_500L)),
            TimelineBookmark("b2", "Goal Replay", 2000L, mapOf(0 to 90_000L))
        )
        val encoded = BookmarkCodec.encodeList(list)
        val decoded = BookmarkCodec.decodeList(encoded)
        assertEquals(2, decoded.size)
        assertEquals("Chorus\tDrop", decoded[0].label)
        assertEquals(42_000L, decoded[0].slotPositionsMs[0])
        assertEquals(37_500L, decoded[0].slotPositionsMs[1])
        assertEquals(90_000L, decoded[1].slotPositionsMs[0])
    }

    @Test
    fun foldableHingeCalculatorAndKeyboardShortcutMapperHandleAllCases() {
        val verticalFold = FoldableHingeCalculator.computeHingeSplit(
            isVerticalHinge = true,
            hingeCenterPx = 1100,
            containerSpanPx = 2200
        )
        assertNotNull(verticalFold)
        assertEquals(LayoutMode.DUAL_HORIZONTAL, verticalFold!!.layoutMode)
        assertEquals(0.5f, verticalFold.splitRatio, 0.001f)

        val tabletopFold = FoldableHingeCalculator.computeHingeSplit(
            isVerticalHinge = false,
            hingeCenterPx = 900,
            containerSpanPx = 1800
        )
        assertEquals(LayoutMode.DUAL_VERTICAL, tabletopFold!!.layoutMode)
        assertNull(FoldableHingeCalculator.computeHingeSplit(true, 0, 1000))

        assertEquals(ShortcutAction.PlayPauseAll, KeyboardShortcutMapper.mapKey(KeyboardShortcutMapper.KEYCODE_SPACE))
        assertEquals(ShortcutAction.MasterJump(-5_000L), KeyboardShortcutMapper.mapKey(KeyboardShortcutMapper.KEYCODE_DPAD_LEFT, false))
        assertEquals(ShortcutAction.MasterJump(10_000L), KeyboardShortcutMapper.mapKey(KeyboardShortcutMapper.KEYCODE_DPAD_RIGHT, true))
        assertEquals(ShortcutAction.ToggleCompareWipe, KeyboardShortcutMapper.mapKey(KeyboardShortcutMapper.KEYCODE_C))
        assertEquals(ShortcutAction.SwitchLayoutCount(6), KeyboardShortcutMapper.mapKey(KeyboardShortcutMapper.KEYCODE_6))
        assertEquals(ShortcutAction.StepGlobalSpeed(+1), KeyboardShortcutMapper.mapKey(KeyboardShortcutMapper.KEYCODE_RIGHT_BRACKET))
    }

    @Test
    fun stepAllVisibleSpeedCoversExpandedQuarterToFourXRange() {
        var state = MultiPlayerState()
            .assignSingle(0, "content://a", "a.mp4")
            .assignSingle(1, "content://b", "b.mp4")

        state = state.stepAllVisibleSpeed(-1) // 1.0 -> 0.75
        assertEquals(0.75f, state.slots[0].speed, 0.001f)
        assertEquals(0.75f, state.slots[1].speed, 0.001f)

        state = state.stepAllVisibleSpeed(-1).stepAllVisibleSpeed(-1) // 0.75 -> 0.5 -> 0.25
        assertEquals(0.25f, state.slots[0].speed, 0.001f)

        state = state.setAllVisibleSpeed(4.0f)
        assertEquals("4x", state.currentGlobalSpeedLabel())
    }
}
