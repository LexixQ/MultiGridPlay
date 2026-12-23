package dev.lexix.multigridplay.model

/**
 * Pure sidechain attack/hold/release envelope calculator for opt-in Smart Audio Ducking (#38).
 *
 * When the designated Lead slot's live PCM RMS exceeds [SPEECH_THRESHOLD], non-lead slots
 * duck smoothly to [DUCKED_GAIN] (25%) and hold for [HOLD_MS] to prevent speech-gap pumping.
 */
data class AudioDuckingEnvelope(
    val currentNonLeadMultiplier: Float = 1.0f,
    val holdUntilMs: Long = 0L
) {
    fun step(
        leadRms: Float,
        nowMs: Long,
        deltaMs: Long
    ): AudioDuckingEnvelope {
        val safeDelta = deltaMs.coerceIn(1L, 1_000L)
        val safeRms = if (leadRms.isFinite()) leadRms.coerceAtLeast(0f) else 0f

        val nextHoldUntil = if (safeRms >= SPEECH_THRESHOLD) {
            nowMs + HOLD_MS
        } else {
            holdUntilMs
        }

        val shouldDuck = safeRms >= SPEECH_THRESHOLD || nowMs < nextHoldUntil
        val target = if (shouldDuck) DUCKED_GAIN else 1.0f

        val nextMultiplier = if (target < currentNonLeadMultiplier) {
            val stepDown = (1.0f - DUCKED_GAIN) * (safeDelta.toFloat() / ATTACK_MS.toFloat())
            (currentNonLeadMultiplier - stepDown).coerceAtLeast(target)
        } else if (target > currentNonLeadMultiplier) {
            val stepUp = (1.0f - DUCKED_GAIN) * (safeDelta.toFloat() / RELEASE_MS.toFloat())
            (currentNonLeadMultiplier + stepUp).coerceAtMost(target)
        } else {
            target
        }

        return AudioDuckingEnvelope(
            currentNonLeadMultiplier = nextMultiplier.coerceIn(DUCKED_GAIN, 1.0f),
            holdUntilMs = nextHoldUntil
        )
    }

    companion object {
        const val SPEECH_THRESHOLD: Float = 0.045f
        const val DUCKED_GAIN: Float = 0.25f
        const val HOLD_MS: Long = 650L
        const val ATTACK_MS: Long = 150L
        const val RELEASE_MS: Long = 500L
    }
}
