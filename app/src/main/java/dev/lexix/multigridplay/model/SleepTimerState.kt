package dev.lexix.multigridplay.model

import java.util.Locale

/**
 * Pure immutable countdown & 10-second linear audio fade-out state for Sleep Timer (#50).
 */
data class SleepTimerState(
    val isActive: Boolean = false,
    val endRealtimeMs: Long = 0L
) {
    fun remainingMs(nowRealtimeMs: Long): Long {
        if (!isActive) return 0L
        return (endRealtimeMs - nowRealtimeMs).coerceAtLeast(0L)
    }

    fun isExpired(nowRealtimeMs: Long): Boolean {
        return isActive && nowRealtimeMs >= endRealtimeMs
    }

    /**
     * Returns 1.0 until the final 10 seconds, then smoothly fades linearly to 0.0.
     */
    fun fadeMultiplier(nowRealtimeMs: Long): Float {
        if (!isActive) return 1.0f
        val remaining = remainingMs(nowRealtimeMs)
        if (remaining <= 0L) return 0f
        if (remaining >= FADE_DURATION_MS) return 1.0f
        return (remaining.toFloat() / FADE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
    }

    companion object {
        const val FADE_DURATION_MS: Long = 10_000L
        const val MIN_MINUTES: Int = 1
        const val MAX_MINUTES: Int = 480
        val PRESET_MINUTES: List<Int> = listOf(15, 30, 45, 60)

        fun start(minutes: Int, nowRealtimeMs: Long): SleepTimerState {
            val clampedMin = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
            return SleepTimerState(
                isActive = true,
                endRealtimeMs = nowRealtimeMs + clampedMin * 60_000L
            )
        }

        fun inactive(): SleepTimerState = SleepTimerState()

        fun formatRemaining(remainingMs: Long): String {
            if (remainingMs <= 0L) return "00:00"
            val totalSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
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
