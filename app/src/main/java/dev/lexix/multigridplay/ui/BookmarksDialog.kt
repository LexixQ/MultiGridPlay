package dev.lexix.multigridplay.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.data.TimelineBookmark
import dev.lexix.multigridplay.model.MultiPlayerState

/**
 * Multi-slot Timeline Bookmarks dialog (#44): bookmark current timestamps across
 * active videos and jump straight back to any saved moment in one tap.
 */
object BookmarksDialog {

    fun show(
        context: Context,
        bookmarksProvider: () -> List<TimelineBookmark>,
        onAddBookmarkNow: (label: String) -> Unit,
        onJumpToBookmark: (TimelineBookmark) -> Unit,
        onDeleteBookmark: (String) -> Unit,
        onClearAll: () -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
        }

        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(listContainer)

        var dialogRef: AlertDialog? = null

        fun rebuild() {
            listContainer.removeAllViews()
            val bookmarks = bookmarksProvider()
            if (bookmarks.isEmpty()) {
                listContainer.addView(
                    TextView(context).apply {
                        text = context.getString(R.string.bookmarks_empty)
                        setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                        textSize = 12f
                        setPadding(dp(4), dp(8), dp(4), dp(8))
                    }
                )
                return
            }

            for (bm in bookmarks) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(6), 0, dp(6))
                }

                val summary = bm.slotPositionsMs.entries
                    .sortedBy { it.key }
                    .joinToString(" • ") { "#${it.key + 1}: ${MultiPlayerState.formatTimeMs(it.value)}" }

                val infoCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        onJumpToBookmark(bm)
                        dialogRef?.dismiss()
                    }
                }
                infoCol.addView(
                    TextView(context).apply {
                        text = bm.label
                        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                        textSize = 13f
                        setTypeface(null, Typeface.BOLD)
                    }
                )
                infoCol.addView(
                    TextView(context).apply {
                        text = summary
                        setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                        textSize = 11f
                    }
                )
                row.addView(infoCol)

                val delBtn = TextView(context).apply {
                    text = context.getString(R.string.presets_delete_btn)
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                    textSize = 11f
                    setBackgroundResource(R.drawable.bg_pill_inactive)
                    setPadding(dp(8), dp(6), dp(8), dp(6))
                    setOnClickListener {
                        onDeleteBookmark(bm.id)
                        rebuild()
                    }
                }
                row.addView(delBtn)
                listContainer.addView(row)
            }
        }

        rebuild()
        val scroll = ScrollView(context).apply { addView(root) }
        dialogRef = AlertDialog.Builder(context)
            .setTitle(R.string.bookmarks_dialog_title)
            .setView(scroll)
            .setNeutralButton(R.string.bookmarks_add_now, null)
            .setNegativeButton(R.string.bookmarks_clear_all) { _, _ -> onClearAll() }
            .setPositiveButton(R.string.ok, null)
            .create()

        dialogRef.setOnShowListener {
            dialogRef.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                promptLabel(context) { label ->
                    onAddBookmarkNow(label)
                    rebuild()
                }
            }
        }
        dialogRef.show()
    }

    private fun promptLabel(context: Context, onConfirmed: (String) -> Unit) {
        val density = context.resources.displayMetrics.density
        val input = EditText(context).apply {
            hint = context.getString(R.string.bookmarks_label_hint)
            setSingleLine(true)
            setPadding((16 * density).toInt(), (12 * density).toInt(), (16 * density).toInt(), (12 * density).toInt())
        }
        AlertDialog.Builder(context)
            .setTitle(R.string.bookmarks_add_now)
            .setView(input)
            .setPositiveButton(R.string.presets_save_btn) { _, _ ->
                onConfirmed(input.text?.toString()?.trim().orEmpty())
            }
            .setNegativeButton(R.string.presets_cancel_btn, null)
            .show()
    }
}
