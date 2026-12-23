package dev.lexix.multigridplay.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.data.WorkspacePreset

/**
 * Workspace Presets (#27) & Playback Resume (#28) management dialog.
 */
object WorkspacePresetDialog {

    fun show(
        context: Context,
        presetsProvider: () -> List<WorkspacePreset>,
        resumeEnabled: Boolean,
        onToggleResume: (Boolean) -> Unit,
        onClearResumePositions: () -> Unit,
        onSaveNewPreset: (name: String) -> Unit,
        onLoadPreset: (WorkspacePreset) -> Unit,
        onDeletePreset: (String) -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
        }

        // Resume toggle (#28)
        val resumeCheck = CheckBox(context).apply {
            text = context.getString(R.string.resume_toggle_label)
            isChecked = resumeEnabled
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            textSize = 13f
            setOnCheckedChangeListener { _, checked -> onToggleResume(checked) }
        }
        root.addView(resumeCheck)

        val clearResumeBtn = TextView(context).apply {
            text = context.getString(R.string.resume_clear_btn)
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            textSize = 12f
            setPadding(dp(4), dp(4), dp(4), dp(12))
            setOnClickListener { onClearResumePositions() }
        }
        root.addView(clearResumeBtn)

        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(listContainer)

        var dialogRef: AlertDialog? = null

        fun rebuildList() {
            listContainer.removeAllViews()
            val presets = presetsProvider()
            if (presets.isEmpty()) {
                listContainer.addView(
                    TextView(context).apply {
                        text = context.getString(R.string.presets_empty)
                        setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                        textSize = 12f
                        setPadding(dp(4), dp(8), dp(4), dp(8))
                    }
                )
                return
            }

            for (preset in presets) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(6), 0, dp(6))
                }

                val infoCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                infoCol.addView(
                    TextView(context).apply {
                        text = preset.name
                        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                        textSize = 13f
                        setTypeface(null, Typeface.BOLD)
                    }
                )
                infoCol.addView(
                    TextView(context).apply {
                        text = context.getString(
                            R.string.presets_summary_format,
                            preset.layoutMode.name,
                            preset.slots.size
                        )
                        setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                        textSize = 11f
                    }
                )
                row.addView(infoCol)

                val loadChip = TextView(context).apply {
                    text = context.getString(R.string.presets_load_btn)
                    setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setBackgroundResource(R.drawable.bg_pill_active)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) }
                    setOnClickListener {
                        onLoadPreset(preset)
                        dialogRef?.dismiss()
                    }
                }
                row.addView(loadChip)

                val deleteChip = TextView(context).apply {
                    text = context.getString(R.string.presets_delete_btn)
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                    textSize = 11f
                    setBackgroundResource(R.drawable.bg_pill_inactive)
                    setPadding(dp(8), dp(6), dp(8), dp(6))
                    setOnClickListener {
                        onDeletePreset(preset.id)
                        rebuildList()
                    }
                }
                row.addView(deleteChip)

                listContainer.addView(row)
            }
        }

        rebuildList()

        val scroll = ScrollView(context).apply { addView(root) }
        dialogRef = AlertDialog.Builder(context)
            .setTitle(R.string.presets_dialog_title)
            .setView(scroll)
            .setNeutralButton(R.string.presets_save_current, null)
            .setPositiveButton(R.string.ok, null)
            .create()

        dialogRef.setOnShowListener {
            dialogRef.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                promptSaveName(context) { name ->
                    onSaveNewPreset(name)
                    rebuildList()
                }
            }
        }
        dialogRef.show()
    }

    private fun promptSaveName(context: Context, onConfirmed: (String) -> Unit) {
        val density = context.resources.displayMetrics.density
        val input = EditText(context).apply {
            hint = context.getString(R.string.presets_name_hint)
            setSingleLine(true)
            setPadding((16 * density).toInt(), (12 * density).toInt(), (16 * density).toInt(), (12 * density).toInt())
        }
        AlertDialog.Builder(context)
            .setTitle(R.string.presets_save_dialog_title)
            .setView(input)
            .setPositiveButton(R.string.presets_save_btn) { _, _ ->
                onConfirmed(input.text?.toString()?.trim().orEmpty())
            }
            .setNegativeButton(R.string.presets_cancel_btn, null)
            .show()
    }
}
