package dev.lexix.multigridplay.model

import java.util.Locale

data class MultiPlayerState(
    val layoutMode: LayoutMode = LayoutMode.DUAL_VERTICAL,
    val soloSlotIndex: Int? = null,
    val audioSoloSlotIndex: Int? = null,
    val audioDuckingLeadSlotIndex: Int? = null,
    val swapSourceSlotIndex: Int? = null,
    val isCompareWipeMode: Boolean = false,
    val compareWipeFraction: Float = 0.5f,
    val isImmersive: Boolean = false,
    val isTouchLocked: Boolean = false,
    val isBackgroundAudioEnabled: Boolean = false,
    val isMasterSeekVisible: Boolean = false,
    val masterVolume: Float = 1.0f,
    val lastNonZeroMasterVolume: Float = 1.0f,
    val isMasterMuted: Boolean = false,
    val syncLock: SyncLockState = SyncLockState(),
    val splitRatios: SplitRatios = SplitRatios(),
    val slots: List<SlotState> = List(MAX_SLOTS) { SlotState(index = it) }
) {
    init {
        require(slots.size == MAX_SLOTS) { "slots size must be $MAX_SLOTS" }
        require(soloSlotIndex == null || soloSlotIndex in 0 until MAX_SLOTS) {
            "soloSlotIndex out of bounds: $soloSlotIndex"
        }
        require(audioSoloSlotIndex == null || audioSoloSlotIndex in 0 until MAX_SLOTS) {
            "audioSoloSlotIndex out of bounds: $audioSoloSlotIndex"
        }
        require(audioDuckingLeadSlotIndex == null || audioDuckingLeadSlotIndex in 0 until MAX_SLOTS) {
            "audioDuckingLeadSlotIndex out of bounds: $audioDuckingLeadSlotIndex"
        }
        require(swapSourceSlotIndex == null || swapSourceSlotIndex in 0 until MAX_SLOTS) {
            "swapSourceSlotIndex out of bounds: $swapSourceSlotIndex"
        }
    }

    val effectiveMasterVolume: Float
        get() = if (isMasterMuted) 0f else masterVolume.coerceIn(0f, 1f)

    val masterVolumePercent: Int
        get() = (effectiveMasterVolume * 100f).toInt().coerceIn(0, 100)

    fun visibleSlotIndices(): List<Int> {
        val solo = soloSlotIndex
        return when {
            solo != null -> listOf(solo)
            isCompareWipeMode -> listOf(0, 1)
            else -> (0 until layoutMode.visibleCount).toList()
        }
    }

    fun hiddenSlotIndices(): List<Int> {
        val visible = visibleSlotIndices().toSet()
        return (0 until MAX_SLOTS).filter { it !in visible }
    }

    fun hasAnyVisiblePlaying(): Boolean {
        return visibleSlotIndices().any { slots[it].hasMedia && slots[it].isPlaying }
    }

    fun visibleLoadedSlotIndices(): List<Int> {
        return visibleSlotIndices().filter { slots[it].hasMedia }
    }

    fun effectiveVolumeForSlot(slotIndex: Int): Float {
        if (slotIndex !in 0 until MAX_SLOTS) return 0f
        if (isMasterMuted || masterVolume <= 0f) return 0f
        val soloAudio = audioSoloSlotIndex
        if (soloAudio != null && soloAudio != slotIndex) {
            return 0f
        }
        return (slots[slotIndex].effectiveVolume * effectiveMasterVolume).coerceIn(0f, SlotState.MAX_VOLUME)
    }

    fun isSilencedByAudioSolo(slotIndex: Int): Boolean {
        return audioSoloSlotIndex != null && audioSoloSlotIndex != slotIndex
    }

    // region Master Audio (#14)

    fun setMasterVolume(rawVolume: Float): MultiPlayerState {
        val clamped = rawVolume.coerceIn(0f, 1f)
        return if (clamped == 0f) {
            copy(masterVolume = 0f, isMasterMuted = true)
        } else {
            copy(masterVolume = clamped, lastNonZeroMasterVolume = clamped, isMasterMuted = false)
        }
    }

    fun toggleMasterMute(): MultiPlayerState {
        return if (isMasterMuted || masterVolume == 0f) {
            val restored = lastNonZeroMasterVolume.coerceIn(0.1f, 1f)
            copy(isMasterMuted = false, masterVolume = restored)
        } else {
            copy(isMasterMuted = true, lastNonZeroMasterVolume = masterVolume.coerceIn(0.1f, 1f))
        }
    }

    // endregion

    // region Audio Solo (#12), Master Seek (#18), Sync Lock (#19), Touch Lock (#23), Background Audio (#32)

    fun toggleAudioSolo(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        if (audioSoloSlotIndex == slotIndex) {
            return copy(audioSoloSlotIndex = null)
        }
        if (!slots[slotIndex].hasMedia) return this
        val target = slots[slotIndex]
        val unmutedTarget = if (target.isMuted || target.volume == 0f) {
            target.copy(
                isMuted = false,
                volume = target.lastNonZeroVolume.coerceIn(0.1f, SlotState.MAX_VOLUME)
            )
        } else {
            target
        }
        return copy(audioSoloSlotIndex = slotIndex).updateSlot(slotIndex) { unmutedTarget }
    }

    fun clearAudioSolo(): MultiPlayerState {
        if (audioSoloSlotIndex == null) return this
        return copy(audioSoloSlotIndex = null)
    }

    fun toggleAudioDuckingLead(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        if (audioDuckingLeadSlotIndex == slotIndex) {
            return copy(audioDuckingLeadSlotIndex = null)
        }
        if (!slots[slotIndex].hasMedia) return this
        return copy(audioDuckingLeadSlotIndex = slotIndex)
    }

    fun clearAudioDuckingLead(): MultiPlayerState =
        if (audioDuckingLeadSlotIndex == null) this else copy(audioDuckingLeadSlotIndex = null)

    fun toggleCompareWipeMode(): MultiPlayerState {
        val nextWipe = !isCompareWipeMode
        return copy(
            isCompareWipeMode = nextWipe,
            soloSlotIndex = if (nextWipe) null else soloSlotIndex,
            swapSourceSlotIndex = null
        ).pauseHiddenSlots()
    }

    fun withCompareWipeFraction(raw: Float): MultiPlayerState {
        val clamped = if (raw.isFinite()) raw.coerceIn(MIN_WIPE_FRACTION, MAX_WIPE_FRACTION) else 0.5f
        return copy(compareWipeFraction = clamped)
    }

    fun withMasterSeekVisible(visible: Boolean): MultiPlayerState = copy(isMasterSeekVisible = visible)

    fun toggleMasterSeekVisible(): MultiPlayerState = copy(isMasterSeekVisible = !isMasterSeekVisible)

    fun withSyncLock(lock: SyncLockState): MultiPlayerState = copy(syncLock = lock)

    fun unlockSync(): MultiPlayerState = if (!syncLock.isLocked) this else copy(syncLock = syncLock.unlock())

    fun withTouchLocked(locked: Boolean): MultiPlayerState {
        return copy(
            isTouchLocked = locked,
            swapSourceSlotIndex = if (locked) null else swapSourceSlotIndex,
            slots = if (locked) slots.map { it.copy(controlsVisible = false) } else slots
        )
    }

    fun withBackgroundAudioEnabled(enabled: Boolean): MultiPlayerState {
        return copy(isBackgroundAudioEnabled = enabled)
    }

    // endregion

    // region Layouts, Splits, Swap & Solo

    fun withLayoutMode(mode: LayoutMode): MultiPlayerState {
        val next = copy(
            layoutMode = mode,
            soloSlotIndex = null,
            swapSourceSlotIndex = null,
            isCompareWipeMode = false
        )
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

    fun withSplitRatios(ratios: SplitRatios): MultiPlayerState = copy(splitRatios = ratios)

    fun resetSplitRatiosForCurrentMode(): MultiPlayerState =
        copy(splitRatios = splitRatios.resetForMode(layoutMode))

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

    fun cancelSwap(): MultiPlayerState =
        if (swapSourceSlotIndex == null) this else copy(swapSourceSlotIndex = null)

    fun swapSlots(firstIndex: Int, secondIndex: Int): MultiPlayerState {
        if (firstIndex !in 0 until MAX_SLOTS || secondIndex !in 0 until MAX_SLOTS) return this
        if (firstIndex == secondIndex) return copy(swapSourceSlotIndex = null)

        val updated = slots.toMutableList()
        val first = updated[firstIndex]
        val second = updated[secondIndex]
        updated[firstIndex] = second.copy(index = firstIndex, controlsVisible = false)
        updated[secondIndex] = first.copy(index = secondIndex, controlsVisible = false)

        val nextAudioSolo = when (audioSoloSlotIndex) {
            firstIndex -> secondIndex
            secondIndex -> firstIndex
            else -> audioSoloSlotIndex
        }
        val nextDuckLead = when (audioDuckingLeadSlotIndex) {
            firstIndex -> secondIndex
            secondIndex -> firstIndex
            else -> audioDuckingLeadSlotIndex
        }

        return copy(
            swapSourceSlotIndex = null,
            audioSoloSlotIndex = nextAudioSolo,
            audioDuckingLeadSlotIndex = nextDuckLead,
            syncLock = syncLock.swapSlots(firstIndex, secondIndex),
            slots = updated.toList()
        ).pauseHiddenSlots()
    }

    fun toggleSolo(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val nextSolo = if (soloSlotIndex == slotIndex) null else slotIndex
        return copy(soloSlotIndex = nextSolo, swapSourceSlotIndex = null).pauseHiddenSlots()
    }

    fun exitSolo(): MultiPlayerState =
        if (soloSlotIndex == null) this else copy(soloSlotIndex = null)

    fun withImmersive(immersive: Boolean): MultiPlayerState = copy(isImmersive = immersive)

    // endregion

    // region Media Assignment & Playlists (#9, #26)

    fun assignSingle(slotIndex: Int, uriString: String, displayName: String): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS || uriString.isBlank()) return this
        val cleanName = displayName.ifBlank { "Video ${slotIndex + 1}" }
        val entry = PlaylistEntry(uriString, cleanName)
        return copy(syncLock = syncLock.withoutSlot(slotIndex)).updateSlot(slotIndex) { slot ->
            slot.copy(
                uriString = uriString,
                displayName = cleanName,
                playlist = listOf(entry),
                playlistIndex = 0,
                isPlaying = true,
                transform = VideoTransformState(),
                audioDelayMs = 0L,
                abLoopStartMs = null,
                abLoopEndMs = null,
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
            valid.size >= 7 -> LayoutMode.NINE
            valid.size >= 5 -> if (layoutMode.isSix) layoutMode else {
                if (preferHorizontal) LayoutMode.SIX_LANDSCAPE else LayoutMode.SIX_PORTRAIT
            }
            valid.size == 4 -> if (layoutMode.isQuad || layoutMode.isSix || layoutMode.isNine) layoutMode else LayoutMode.QUAD
            valid.size == 3 -> if (layoutMode.visibleCount >= 3) layoutMode else {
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

    fun addToSlotPlaylist(slotIndex: Int, items: List<Pair<String, String>>): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val additions = items
            .filter { it.first.isNotBlank() }
            .mapIndexed { idx, (uri, name) ->
                PlaylistEntry(uri, name.ifBlank { "Video ${idx + 1}" })
            }
        if (additions.isEmpty()) return this

        val currentSlot = slots[slotIndex]
        if (!currentSlot.hasMedia) {
            val first = additions.first()
            return assignSingle(slotIndex, first.uriString, first.displayName).updateSlot(slotIndex) { s ->
                s.copy(playlist = additions, playlistIndex = 0)
            }
        }

        val existing = if (currentSlot.playlist.isNotEmpty()) {
            currentSlot.playlist
        } else {
            listOf(PlaylistEntry(currentSlot.uriString!!, currentSlot.displayName))
        }
        return updateSlot(slotIndex) { slot ->
            slot.copy(playlist = existing + additions)
        }
    }

    fun selectPlaylistIndex(slotIndex: Int, targetIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val slot = slots[slotIndex]
        if (targetIndex !in slot.playlist.indices) return this
        val item = slot.playlist[targetIndex]
        return copy(syncLock = syncLock.withoutSlot(slotIndex)).updateSlot(slotIndex) { s ->
            s.copy(
                uriString = item.uriString,
                displayName = item.displayName,
                playlistIndex = targetIndex,
                isPlaying = true,
                abLoopStartMs = null,
                abLoopEndMs = null,
                externalSubtitleUri = null,
                externalSubtitleName = "",
                subtitlesEnabled = false,
                hasEmbeddedSubtitles = false,
                errorMessage = null
            )
        }
    }

    fun advanceSlotPlaylist(
        slotIndex: Int,
        randomIndexProvider: (size: Int, currentIdx: Int) -> Int = { size, current ->
            if (size <= 1) 0 else {
                var candidate = (0 until size).random()
                if (candidate == current) candidate = (current + 1) % size
                candidate
            }
        }
    ): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val slot = slots[slotIndex]
        if (slot.playlist.size <= 1) return this

        val nextIdx = if (slot.isShuffle) {
            randomIndexProvider(slot.playlist.size, slot.playlistIndex).coerceIn(slot.playlist.indices)
        } else {
            val candidate = slot.playlistIndex + 1
            if (candidate < slot.playlist.size) {
                candidate
            } else if (slot.isLooping) {
                0
            } else {
                return setPlaying(slotIndex, false)
            }
        }
        return selectPlaylistIndex(slotIndex, nextIdx)
    }

    fun previousSlotPlaylist(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val slot = slots[slotIndex]
        if (slot.playlist.size <= 1) return this
        val prevIdx = if (slot.playlistIndex > 0) slot.playlistIndex - 1 else slot.playlist.lastIndex
        return selectPlaylistIndex(slotIndex, prevIdx)
    }

    fun toggleSlotShuffle(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { it.copy(isShuffle = !it.isShuffle) }
    }

    fun removePlaylistEntry(slotIndex: Int, entryIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val slot = slots[slotIndex]
        if (entryIndex !in slot.playlist.indices) return this
        val remaining = slot.playlist.toMutableList().apply { removeAt(entryIndex) }.toList()
        if (remaining.isEmpty()) return clearSlot(slotIndex)

        return if (entryIndex == slot.playlistIndex) {
            val nextIdx = entryIndex.coerceAtMost(remaining.lastIndex)
            val nextItem = remaining[nextIdx]
            copy(syncLock = syncLock.withoutSlot(slotIndex)).updateSlot(slotIndex) { s ->
                s.copy(
                    uriString = nextItem.uriString,
                    displayName = nextItem.displayName,
                    playlist = remaining,
                    playlistIndex = nextIdx,
                    abLoopStartMs = null,
                    abLoopEndMs = null
                )
            }
        } else {
            val adjustedIdx = if (entryIndex < slot.playlistIndex) slot.playlistIndex - 1 else slot.playlistIndex
            updateSlot(slotIndex) { s -> s.copy(playlist = remaining, playlistIndex = adjustedIdx) }
        }
    }

    fun clearSlot(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val nextSolo = if (soloSlotIndex == slotIndex) null else soloSlotIndex
        val nextAudioSolo = if (audioSoloSlotIndex == slotIndex) null else audioSoloSlotIndex
        val nextDuckLead = if (audioDuckingLeadSlotIndex == slotIndex) null else audioDuckingLeadSlotIndex
        val nextSwap = if (swapSourceSlotIndex == slotIndex) null else swapSourceSlotIndex
        return copy(
            soloSlotIndex = nextSolo,
            audioSoloSlotIndex = nextAudioSolo,
            audioDuckingLeadSlotIndex = nextDuckLead,
            swapSourceSlotIndex = nextSwap,
            syncLock = syncLock.withoutSlot(slotIndex)
        ).updateSlot(slotIndex) {
            SlotState(index = slotIndex, isLooping = slots[slotIndex].isLooping)
        }
    }

    fun applyDefaultLoopToEmptySlots(loopEnabled: Boolean): MultiPlayerState {
        return copy(
            slots = slots.map { slot ->
                if (!slot.hasMedia) slot.copy(isLooping = loopEnabled) else slot
            }
        )
    }

    // endregion

    // region Playback, Speed (#22), Audio Delay (#15), A-B Loop (#21), Transform (#7, #8)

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
        val clamped = rawVolume.coerceIn(0f, SlotState.MAX_VOLUME)
        val releaseAudioSolo = audioSoloSlotIndex != null && audioSoloSlotIndex != slotIndex && clamped > 0f
        val base = if (releaseAudioSolo) copy(audioSoloSlotIndex = null) else this
        return base.updateSlot(slotIndex) { slot ->
            if (clamped == 0f) {
                slot.copy(volume = 0f, isMuted = true)
            } else {
                slot.copy(volume = clamped, lastNonZeroVolume = clamped, isMuted = false)
            }
        }
    }

    fun toggleMute(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        if (audioSoloSlotIndex != null && audioSoloSlotIndex != slotIndex) {
            return copy(audioSoloSlotIndex = null).updateSlot(slotIndex) { slot ->
                if (slot.isMuted || slot.volume == 0f) {
                    val restored = slot.lastNonZeroVolume.coerceIn(0.1f, SlotState.MAX_VOLUME)
                    slot.copy(isMuted = false, volume = restored)
                } else {
                    slot
                }
            }
        }
        return updateSlot(slotIndex) { slot ->
            if (slot.isMuted || slot.volume == 0f) {
                val restored = slot.lastNonZeroVolume.coerceIn(0.1f, SlotState.MAX_VOLUME)
                slot.copy(isMuted = false, volume = restored)
            } else {
                slot.copy(isMuted = true, lastNonZeroVolume = slot.volume.coerceIn(0.1f, SlotState.MAX_VOLUME))
            }
        }
    }

    fun toggleLoop(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { it.copy(isLooping = !it.isLooping) }
    }

    fun cycleSpeed(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { slot ->
            val currentIdx = SlotState.SPEED_STEPS.indexOfFirst { it == slot.speed }
            val nextSpeed = if (currentIdx < 0) 1.0f else {
                SlotState.SPEED_STEPS[(currentIdx + 1) % SlotState.SPEED_STEPS.size]
            }
            slot.copy(speed = nextSpeed)
        }
    }

    fun setAllVisibleSpeed(speed: Float): MultiPlayerState {
        val valid = SlotState.SPEED_STEPS.minByOrNull { kotlin.math.abs(it - speed) } ?: 1.0f
        val visible = visibleSlotIndices().toSet()
        return copy(
            slots = slots.map { slot ->
                if (slot.index in visible && slot.hasMedia) slot.copy(speed = valid) else slot
            }
        )
    }

    fun cycleAllVisibleSpeed(): MultiPlayerState {
        val visibleLoaded = visibleLoadedSlotIndices()
        if (visibleLoaded.isEmpty()) return this
        val currentSpeed = slots[visibleLoaded.first()].speed
        val allSame = visibleLoaded.all { slots[it].speed == currentSpeed }
        val nextSpeed = if (!allSame) {
            // First tap syncs mismatched slots to the lead slot's speed (or 1x if lead is 1x -> next step).
            if (currentSpeed == 1.0f) 1.0f else currentSpeed
        } else {
            val idx = SlotState.SPEED_STEPS.indexOfFirst { it == currentSpeed }
            if (idx < 0) 1.0f else SlotState.SPEED_STEPS[(idx + 1) % SlotState.SPEED_STEPS.size]
        }
        return setAllVisibleSpeed(nextSpeed)
    }

    fun stepAllVisibleSpeed(direction: Int): MultiPlayerState {
        val visibleLoaded = visibleLoadedSlotIndices()
        if (visibleLoaded.isEmpty()) return this
        val current = slots[visibleLoaded.first()].speed
        val idx = SlotState.SPEED_STEPS.indexOfFirst { it == current }.let { if (it < 0) 3 else it }
        val targetIdx = (idx + if (direction >= 0) 1 else -1).coerceIn(0, SlotState.SPEED_STEPS.lastIndex)
        return setAllVisibleSpeed(SlotState.SPEED_STEPS[targetIdx])
    }

    fun currentGlobalSpeedLabel(): String {
        val visibleLoaded = visibleLoadedSlotIndices()
        if (visibleLoaded.isEmpty()) return "1x"
        val first = slots[visibleLoaded.first()].speed
        val allSame = visibleLoaded.all { slots[it].speed == first }
        return if (allSame) SlotState.formatSpeed(first) else "~"
    }

    fun toggleResize(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { it.copy(isZoomFill = !it.isZoomFill) }
    }

    fun updateSlotTransform(slotIndex: Int, transform: VideoTransformState): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { if (!it.hasMedia) it else it.copy(transform = transform) }
    }

    fun rotateSlot90(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { if (!it.hasMedia) it else it.copy(transform = it.transform.rotate90()) }
    }

    fun toggleSlotFlipHorizontal(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { if (!it.hasMedia) it else it.copy(transform = it.transform.toggleFlipHorizontal()) }
    }

    fun toggleSlotFlipVertical(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { if (!it.hasMedia) it else it.copy(transform = it.transform.toggleFlipVertical()) }
    }

    fun resetSlotTransform(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { if (!it.hasMedia) it else it.copy(transform = VideoTransformState()) }
    }

    fun setSlotAudioDelay(slotIndex: Int, delayMs: Long): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val clamped = delayMs.coerceIn(-SlotState.MAX_AUDIO_DELAY_MS, SlotState.MAX_AUDIO_DELAY_MS)
        return updateSlot(slotIndex) { if (!it.hasMedia) it else it.copy(audioDelayMs = clamped) }
    }

    fun setSlotStereoPan(slotIndex: Int, rawPan: Float): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val clamped = if (rawPan.isFinite()) rawPan.coerceIn(-1f, 1f) else 0f
        val snapped = if (kotlin.math.abs(clamped) < SlotState.PAN_EPSILON) 0f else clamped
        return updateSlot(slotIndex) { if (!it.hasMedia) it else it.copy(stereoPan = snapped) }
    }

    fun nudgeSlotAudioDelay(slotIndex: Int, deltaMs: Long): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return setSlotAudioDelay(slotIndex, slots[slotIndex].audioDelayMs + deltaMs)
    }

    fun cycleAbLoop(slotIndex: Int, currentPositionMs: Long, durationMs: Long): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        val slot = slots[slotIndex]
        if (!slot.hasMedia) return this
        val pos = SyncLockState.clampPosition(currentPositionMs, durationMs)

        return updateSlot(slotIndex) { s ->
            when {
                s.abLoopStartMs == null -> s.copy(abLoopStartMs = pos, abLoopEndMs = null)
                s.abLoopEndMs == null -> {
                    val start = minOf(s.abLoopStartMs, pos)
                    var end = maxOf(s.abLoopStartMs, pos)
                    if (end - start < SlotState.MIN_AB_SPAN_MS) {
                        end = SyncLockState.clampPosition(start + SlotState.MIN_AB_SPAN_MS, durationMs)
                    }
                    if (end <= start) {
                        s.copy(abLoopStartMs = null, abLoopEndMs = null)
                    } else {
                        s.copy(abLoopStartMs = start, abLoopEndMs = end)
                    }
                }
                else -> s.copy(abLoopStartMs = null, abLoopEndMs = null)
            }
        }
    }

    fun clearAbLoop(slotIndex: Int): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS) return this
        return updateSlot(slotIndex) { it.copy(abLoopStartMs = null, abLoopEndMs = null) }
    }

    fun setExternalSubtitle(slotIndex: Int, uriString: String, displayName: String): MultiPlayerState {
        if (slotIndex !in 0 until MAX_SLOTS || uriString.isBlank()) return this
        return updateSlot(slotIndex) { slot ->
            if (!slot.hasMedia) slot else slot.copy(
                externalSubtitleUri = uriString,
                externalSubtitleName = displayName.ifBlank { "Subtitle" },
                subtitlesEnabled = true
            )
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

    // endregion

    private fun pauseHiddenSlots(): MultiPlayerState {
        val visible = visibleSlotIndices().toSet()
        val hidden = hiddenSlotIndices().toSet()
        val nextAudioSolo = audioSoloSlotIndex?.takeIf { it in visible }
        val nextDuckLead = audioDuckingLeadSlotIndex?.takeIf { it in visible }
        return copy(
            audioSoloSlotIndex = nextAudioSolo,
            audioDuckingLeadSlotIndex = nextDuckLead,
            syncLock = syncLock.retainVisibleSlots(visible),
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
        const val MAX_SLOTS: Int = 9
        const val MIN_WIPE_FRACTION: Float = 0.05f
        const val MAX_WIPE_FRACTION: Float = 0.95f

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
