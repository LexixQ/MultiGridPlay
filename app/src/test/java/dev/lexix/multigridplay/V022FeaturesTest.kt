package dev.lexix.multigridplay

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import dev.lexix.multigridplay.data.AppBackupBundle
import dev.lexix.multigridplay.data.AppBackupCodec
import dev.lexix.multigridplay.data.TimelineBookmark
import dev.lexix.multigridplay.data.WorkspacePresetCodec
import dev.lexix.multigridplay.model.AccentTheme
import dev.lexix.multigridplay.model.AppSettings
import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.ScreenOrientationLock
import dev.lexix.multigridplay.model.SleepTimerState
import dev.lexix.multigridplay.model.SlotState
import dev.lexix.multigridplay.model.TopBarTool
import dev.lexix.multigridplay.player.VolumeBoostAudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

@UnstableApi
class V022FeaturesTest {

    @Test
    fun stereoPanGainsAndDspIsolateLeftRightChannelsAndStayBitExactAtCenter() {
        assertEquals(1.0f to 1.0f, VolumeBoostAudioProcessor.stereoChannelGains(0f))
        assertEquals(1.0f to 0.0f, VolumeBoostAudioProcessor.stereoChannelGains(-1f))
        assertEquals(0.0f to 1.0f, VolumeBoostAudioProcessor.stereoChannelGains(1f))
        val (lHalf, rHalf) = VolumeBoostAudioProcessor.stereoChannelGains(-0.5f)
        assertEquals(1.0f, lHalf, 0.001f)
        assertEquals(0.5f, rHalf, 0.001f)

        // Verify actual PCM16 stereo buffer processing under full-left pan
        val processor = VolumeBoostAudioProcessor()
        processor.configure(AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.setBoostGain(1.0f)
        processor.setStereoPan(-1.0f)

        val input = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder())
        input.putShort(12_000).putShort(12_000)
        input.putShort(-8_000).putShort(-8_000)
        input.flip()

        processor.queueInput(input)
        val out = processor.output
        assertEquals(8, out.remaining())
        val outL1 = out.short.toInt()
        val outR1 = out.short.toInt()
        val outL2 = out.short.toInt()
        val outR2 = out.short.toInt()
        assertTrue(kotlin.math.abs(outL1 - 12_000) <= 2)
        assertEquals(0, outR1)
        assertTrue(kotlin.math.abs(outL2 - (-8_000)) <= 2)
        assertEquals(0, outR2)

        // Verify SlotState badge formatting
        assertNull(SlotState.formatStereoPanBadge(0f))
        assertNull(SlotState.formatStereoPanBadge(0.01f))
        assertEquals("L", SlotState.formatStereoPanBadge(-1.0f))
        assertEquals("R", SlotState.formatStereoPanBadge(1.0f))
        assertEquals("L50", SlotState.formatStereoPanBadge(-0.5f))
        assertEquals("R75", SlotState.formatStereoPanBadge(0.75f))
    }

    @Test
    fun sleepTimerComputesRemainingTimeLinearTenSecondFadeAndExpiration() {
        val now = 100_000L
        val timer = SleepTimerState.start(minutes = 15, nowRealtimeMs = now)
        assertTrue(timer.isActive)
        assertEquals(15 * 60_000L, timer.remainingMs(now))
        assertEquals("15:00", SleepTimerState.formatRemaining(timer.remainingMs(now)))
        assertEquals(1.0f, timer.fadeMultiplier(now + 60_000L), 0.001f)
        assertFalse(timer.isExpired(timer.endRealtimeMs - 1L))

        // At 5 seconds remaining, linear fade should be exactly 0.5
        val fiveSecLeft = timer.endRealtimeMs - 5_000L
        assertEquals(0.5f, timer.fadeMultiplier(fiveSecLeft), 0.001f)
        assertEquals("00:05", SleepTimerState.formatRemaining(timer.remainingMs(fiveSecLeft)))

        // At expiration, fade is 0.0 and expired is true
        assertTrue(timer.isExpired(timer.endRealtimeMs))
        assertEquals(0f, timer.fadeMultiplier(timer.endRealtimeMs), 0.001f)
    }

    @Test
    fun orientationLockCyclesAndTopBarToolOrderReordersAndNormalizesCleanly() {
        assertEquals(ScreenOrientationLock.PORTRAIT, ScreenOrientationLock.AUTO.next())
        assertEquals(ScreenOrientationLock.LANDSCAPE, ScreenOrientationLock.PORTRAIT.next())
        assertEquals(ScreenOrientationLock.AUTO, ScreenOrientationLock.LANDSCAPE.next())

        var settings = AppSettings()
        assertEquals(TopBarTool.DEFAULT_ORDER, settings.topBarToolOrder)
        assertEquals(
            listOf(TopBarTool.MASTER_MUTE, TopBarTool.MASTER_SEEK, TopBarTool.SYNC_LOCK),
            settings.orderedPinnedTools()
        )

        // Move SYNC_LOCK left twice so it becomes the very first tool
        settings = settings
            .moveTopBarTool(TopBarTool.SYNC_LOCK, -1)
            .moveTopBarTool(TopBarTool.SYNC_LOCK, -1)
        assertEquals(TopBarTool.SYNC_LOCK, settings.topBarToolOrder.first())
        assertEquals(
            listOf(TopBarTool.SYNC_LOCK, TopBarTool.MASTER_MUTE, TopBarTool.MASTER_SEEK),
            settings.orderedPinnedTools()
        )

        // Decoding a partial/corrupted order restores all missing enum entries without duplicates
        val decoded = TopBarTool.decodeOrder("fullscreen,unknown_id,sleep_timer,fullscreen")
        assertEquals(TopBarTool.entries.size, decoded.size)
        assertEquals(TopBarTool.FULLSCREEN, decoded[0])
        assertEquals(TopBarTool.SLEEP_TIMER, decoded[1])

        // Reset restores default pins and order
        val reset = settings.togglePinnedTool(TopBarTool.SLEEP_TIMER).resetTopBarCustomization()
        assertEquals(TopBarTool.DEFAULT_PINNED, reset.pinnedTopBarTools)
        assertEquals(TopBarTool.DEFAULT_ORDER, reset.topBarToolOrder)
    }

    @Test
    fun offlineBackupCodecRoundTripsSettingsToolbarOrderBookmarksResumeAndLastSession() {
        val customSettings = AppSettings(
            doubleTapSeekSeconds = 10,
            defaultLayoutCount = 3,
            defaultLoopEnabled = false,
            subtitleFontFraction = AppSettings.SUBTITLE_LARGE,
            accentTheme = AccentTheme.EMERALD,
            orientationLock = ScreenOrientationLock.LANDSCAPE,
            autoRestoreLastSession = true,
            pauseOnHeadsetDisconnect = false,
            mediaButtonsEnabled = true,
            pinnedTopBarTools = setOf(TopBarTool.SLEEP_TIMER, TopBarTool.MASTER_MUTE),
            topBarToolOrder = AppSettings().moveTopBarTool(TopBarTool.SLEEP_TIMER, -3).topBarToolOrder
        )

        val sessionState = MultiPlayerState()
            .withLayoutMode(LayoutMode.DUAL_HORIZONTAL)
            .assignSingle(0, "content://vid/left", "left.mp4")
            .setSlotStereoPan(0, -1.0f)
            .assignSingle(1, "content://vid/right", "right.mp4")
            .setSlotStereoPan(1, 1.0f)

        val lastSession = WorkspacePresetCodec.capture(
            id = "last_session",
            name = "Last Session",
            savedAtMs = 1_750_000_000L,
            state = sessionState,
            positionsMs = mapOf(0 to 42_000L, 1 to 18_500L)
        )

        val original = AppBackupBundle(
            settings = customSettings,
            resumeEnabled = false,
            bookmarks = listOf(TimelineBookmark("b1", "Chorus", 1234L, mapOf(0 to 42_000L, 1 to 18_500L))),
            resumePositions = mapOf("content://vid/left" to 42_000L, "content://vid/right" to 18_500L),
            lastSession = lastSession
        )

        val encoded = AppBackupCodec.encode(original)
        val decoded = AppBackupCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(customSettings, decoded!!.settings)
        assertFalse(decoded.resumeEnabled)
        assertEquals(1, decoded.bookmarks.size)
        assertEquals("Chorus", decoded.bookmarks[0].label)
        assertEquals(42_000L, decoded.resumePositions["content://vid/left"])
        assertNotNull(decoded.lastSession)
        val (restoredSession, positions) = WorkspacePresetCodec.restoreToState(decoded.lastSession!!)
        assertEquals(-1.0f, restoredSession.slots[0].stereoPan, 0.001f)
        assertEquals(1.0f, restoredSession.slots[1].stereoPan, 0.001f)
        assertEquals(42_000L, positions[0])

        // Reject malformed/corrupted files cleanly
        assertNull(AppBackupCodec.decode("not a backup file"))
        assertNull(AppBackupCodec.decode(""))
    }
}
