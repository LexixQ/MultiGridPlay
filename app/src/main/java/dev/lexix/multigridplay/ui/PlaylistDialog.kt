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
import dev.lexix.multigridplay.model.SlotState

/**
 * Per-slot Playlist Queue dialog (#26): add videos, play any item, prev/next,
 * toggle shuffle, and long-press to remove an item from the queue.
 */
object PlaylistDialog {

    fun show(
        context: Context,
        slotIndex: Int,
        slotProvider: () -> SlotState,
        onAddVideos: () -> Unit,
        onSelectEntry: (Int) -> Unit,
        onRemoveEntry: (Int) -> Unit,
        onPrevious: () -> Unit,
        onNext: () -> Unit,
        onToggleShuffle: () -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
        }

        val controlsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val hintText = TextView(context).apply {
            text = context.getString(R.string.playlist_remove_hint)
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            textSize = 11f
            setPadding(0, 0, 0, dp(6))
        }

        root.addView(controlsRow)
        root.addView(hintText)
        root.addView(listContainer)

        var dialogRef: AlertDialog? = null

        fun addChip(textStr: String, active: Boolean = false, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = textStr
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setBackgroundResource(if (active) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener { onClick() }
            }
        }

        fun rebuild() {
            val slot = slotProvider()
            dialogRef?.setTitle(context.getString(R.string.playlist_dialog_title, slotIndex + 1, slot.playlist.size))
            controlsRow.removeAllViews()
            listContainer.removeAllViews()

            controlsRow.addView(addChip(context.getString(R.string.playlist_prev)) {
                onPrevious()
                rebuild()
            })
            controlsRow.addView(addChip(context.getString(R.string.playlist_next)) {
                onNext()
                rebuild()
            })
            controlsRow.addView(
                addChip(
                    context.getString(if (slot.isShuffle) R.string.playlist_shuffle_on else R.string.playlist_shuffle_off),
                    active = slot.isShuffle
                ) {
                    onToggleShuffle()
                    rebuild()
                }
            )

            slot.playlist.forEachIndexed { idx, entry ->
                val isCurrent = idx == slot.playlistIndex
                val itemView = TextView(context).apply {
                    text = if (isCurrent) "▶ ${idx + 1}. ${entry.displayName}" else "${idx + 1}. ${entry.displayName}"
                    setTextColor(
                        ContextCompat.getColor(
                            context,
                            if (isCurrent) R.color.accent_red else R.color.text_primary
                        )
                    )
                    textSize = 13f
                    setTypeface(null, if (isCurrent) Typeface.BOLD else Typeface.NORMAL)
                    setPadding(dp(8), dp(10), dp(8), dp(10))
                    setOnClickListener {
                        onSelectEntry(idx)
                        rebuild()
                    }
                    setOnLongClickListener {
                        onRemoveEntry(idx)
                        if (slotProvider().playlist.isEmpty()) {
                            dialogRef?.dismiss()
                        } else {
                            rebuild()
                        }
                        true
                    }
                }
                listContainer.addView(itemView)
            }
        }

        val scroll = ScrollView(context).apply { addView(root) }
        val initialCount = slotProvider().playlist.size
        dialogRef = AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.playlist_dialog_title, slotIndex + 1, initialCount))
            .setView(scroll)
            .setNeutralButton(R.string.playlist_add_videos) { _, _ ->
                onAddVideos()
            }
            .setPositiveButton(R.string.ok, null)
            .create()

        rebuild()
        dialogRef.show()
    }
}
