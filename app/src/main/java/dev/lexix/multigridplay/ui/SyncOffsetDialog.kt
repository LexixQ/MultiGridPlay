package dev.lexix.multigridplay.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.SyncLockState

/**
 * Interactive Multi-Cam Offset Fine-Tune dialog (#19).
 * Lets the user nudge each non-reference camera by ±0.2s / ±1.0s, reset to 0.0s,
 * re-capture live positions, or unlock sync.
 */
object SyncOffsetDialog {

    fun show(
        context: Context,
        stateProvider: () -> MultiPlayerState,
        onNudgeOffset: (slotIndex: Int, deltaMs: Long) -> Unit,
        onResetOffset: (slotIndex: Int) -> Unit,
        onRecapture: () -> Unit,
        onUnlock: () -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(6))
        }

        val subtitle = TextView(context).apply {
            text = context.getString(R.string.sync_dialog_subtitle)
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            textSize = 12f
            setPadding(0, 0, 0, dp(10))
        }
        root.addView(subtitle)

        val rowsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(rowsContainer)

        fun rebuildRows() {
            rowsContainer.removeAllViews()
            val state = stateProvider()
            val lock = state.syncLock
            if (!lock.isLocked) return

            val sortedSlots = lock.offsetsMs.keys.sorted()
            for (slotIdx in sortedSlots) {
                val isAnchor = slotIdx == lock.anchorSlotIndex
                val offsetMs = lock.offsetForSlot(slotIdx)
                val slotName = state.slots[slotIdx].displayName

                val block = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dp(6), 0, dp(8))
                }

                val header = TextView(context).apply {
                    text = if (isAnchor) {
                        "${context.getString(R.string.sync_reference_format, slotIdx + 1)}  ($slotName)"
                    } else {
                        "${context.getString(R.string.sync_slot_offset_format, slotIdx + 1, SyncLockState.formatOffsetMs(offsetMs))}  ($slotName)"
                    }
                    setTextColor(
                        ContextCompat.getColor(
                            context,
                            if (isAnchor) R.color.accent_red else R.color.text_primary
                        )
                    )
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                }
                block.addView(header)

                if (!isAnchor) {
                    val btnRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, dp(6), 0, 0)
                    }

                    fun addChip(labelRes: Int, onClick: () -> Unit) {
                        val chip = TextView(context).apply {
                            text = context.getString(labelRes)
                            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                            textSize = 12f
                            setTypeface(null, Typeface.BOLD)
                            gravity = Gravity.CENTER
                            setBackgroundResource(R.drawable.bg_pill_inactive)
                            setPadding(dp(10), dp(6), dp(10), dp(6))
                            val params = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                marginEnd = dp(6)
                            }
                            layoutParams = params
                            setOnClickListener {
                                onClick()
                                rebuildRows()
                            }
                        }
                        btnRow.addView(chip)
                    }

                    addChip(R.string.nudge_minus_1s) { onNudgeOffset(slotIdx, -1_000L) }
                    addChip(R.string.nudge_minus_200ms) { onNudgeOffset(slotIdx, -200L) }
                    addChip(R.string.sync_reset_zero) { onResetOffset(slotIdx) }
                    addChip(R.string.nudge_plus_200ms) { onNudgeOffset(slotIdx, 200L) }
                    addChip(R.string.nudge_plus_1s) { onNudgeOffset(slotIdx, 1_000L) }

                    block.addView(btnRow)
                }

                rowsContainer.addView(block)
            }
        }

        rebuildRows()

        val scroll = ScrollView(context).apply {
            addView(root)
        }

        val dialog = AlertDialog.Builder(context)
            .setTitle(R.string.sync_dialog_title)
            .setView(scroll)
            .setPositiveButton(R.string.sync_done, null)
            .setNeutralButton(R.string.sync_recapture, null)
            .setNegativeButton(R.string.sync_unlock) { _, _ ->
                onUnlock()
            }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                onRecapture()
                rebuildRows()
            }
        }
        dialog.show()
    }
}
