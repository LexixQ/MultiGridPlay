package dev.lexix.multigridplay.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.model.SlotState
import dev.lexix.multigridplay.player.AudioTrackChoice
import dev.lexix.multigridplay.player.SlotPlayerHost

/**
 * Per-slot Audio Track selector and live ±ms Audio Sync Delay dialog (#15).
 */
@UnstableApi
object AudioTuneDialog {

    fun show(
        context: Context,
        slotIndex: Int,
        host: SlotPlayerHost,
        delayProvider: () -> Long,
        isDuckLeadProvider: () -> Boolean,
        onToggleDuckLead: () -> Unit,
        onSelectAudioTrack: (AudioTrackChoice) -> Unit,
        onNudgeDelay: (deltaMs: Long) -> Unit,
        onResetDelay: () -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(8))
        }

        // Section 1: Audio Sync Delay (±ms)
        val delayHeader = TextView(context).apply {
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8))
        }
        fun refreshDelayLabel() {
            delayHeader.text = context.getString(
                R.string.audio_delay_header_format,
                SlotState.formatAudioDelayMs(delayProvider())
            )
        }
        refreshDelayLabel()
        root.addView(delayHeader)

        val nudgeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(14))
        }
        fun addNudgeChip(labelRes: Int, action: () -> Unit) {
            val chip = TextView(context).apply {
                text = context.getString(labelRes)
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_pill_inactive)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(5) }
                setOnClickListener {
                    action()
                    refreshDelayLabel()
                }
            }
            nudgeRow.addView(chip)
        }
        addNudgeChip(R.string.delay_minus_250) { onNudgeDelay(-250L) }
        addNudgeChip(R.string.delay_minus_50) { onNudgeDelay(-50L) }
        addNudgeChip(R.string.delay_zero) { onResetDelay() }
        addNudgeChip(R.string.delay_plus_50) { onNudgeDelay(50L) }
        addNudgeChip(R.string.delay_plus_250) { onNudgeDelay(250L) }
        root.addView(nudgeRow)

        // Section 1B: Opt-in Smart Audio Ducking Lead (#38)
        val duckBtn = TextView(context).apply {
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        fun refreshDuckButton() {
            val active = isDuckLeadProvider()
            duckBtn.setText(if (active) R.string.duck_lead_active_btn else R.string.duck_lead_btn)
            duckBtn.setBackgroundResource(if (active) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        }
        refreshDuckButton()
        duckBtn.setOnClickListener {
            onToggleDuckLead()
            refreshDuckButton()
        }
        root.addView(duckBtn)

        // Section 2: Audio Tracks
        val tracksHeader = TextView(context).apply {
            text = context.getString(R.string.audio_tracks_header)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(6))
        }
        root.addView(tracksHeader)

        val tracksContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(tracksContainer)

        var dialogRef: AlertDialog? = null
        val tracks = host.getAvailableAudioTracks()
        if (tracks.isEmpty()) {
            tracksContainer.addView(
                TextView(context).apply {
                    text = context.getString(R.string.audio_no_extra_tracks)
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                    textSize = 12f
                    setPadding(0, dp(4), 0, dp(4))
                }
            )
        } else {
            tracks.forEach { choice ->
                val row = TextView(context).apply {
                    text = if (choice.isSelected) "✓ ${choice.label}" else choice.label
                    setTextColor(
                        ContextCompat.getColor(
                            context,
                            if (choice.isSelected) R.color.accent_red else R.color.text_primary
                        )
                    )
                    textSize = 13f
                    setTypeface(null, if (choice.isSelected) Typeface.BOLD else Typeface.NORMAL)
                    setPadding(dp(8), dp(10), dp(8), dp(10))
                    setOnClickListener {
                        onSelectAudioTrack(choice)
                        dialogRef?.dismiss()
                    }
                }
                tracksContainer.addView(row)
            }
        }

        val scroll = ScrollView(context).apply { addView(root) }
        dialogRef = AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.audio_dialog_title, slotIndex + 1))
            .setView(scroll)
            .setPositiveButton(R.string.ok, null)
            .show()
    }
}
