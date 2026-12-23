package dev.lexix.multigridplay.ui

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.model.AccentTheme
import dev.lexix.multigridplay.model.SleepTimerState

/**
 * Sleep Timer dialog (#50): quick 15/30/45/60 min presets, custom minutes input,
 * live remaining status, and one-tap cancel. Audio smoothly fades over the final 10s.
 */
object SleepTimerDialog {

    fun show(
        context: Context,
        timerState: SleepTimerState,
        nowRealtimeMs: Long,
        accentTheme: AccentTheme,
        onStartTimer: (minutes: Int) -> Unit,
        onCancelTimer: () -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(8))
        }

        root.addView(
            TextView(context).apply {
                text = context.getString(R.string.sleep_timer_subtitle)
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                textSize = 12f
                setPadding(0, 0, 0, dp(10))
            }
        )

        if (timerState.isActive) {
            val remainingText = SleepTimerState.formatRemaining(timerState.remainingMs(nowRealtimeMs))
            root.addView(
                TextView(context).apply {
                    text = context.getString(R.string.sleep_timer_active_format, remainingText)
                    setTextColor(ThemeAccentHelper.resolveAccentColor(context, accentTheme))
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setPadding(0, 0, 0, dp(10))
                }
            )
        }

        var dialogRef: AlertDialog? = null

        val presetsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        SleepTimerState.PRESET_MINUTES.forEach { mins ->
            val chip = TextView(context).apply {
                text = context.getString(R.string.sleep_timer_min_format, mins)
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply { marginEnd = dp(6) }
                ThemeAccentHelper.applyPillState(this, false, accentTheme)
                setOnClickListener {
                    onStartTimer(mins)
                    dialogRef?.dismiss()
                }
            }
            presetsRow.addView(chip)
        }
        root.addView(presetsRow)

        val customInput = EditText(context).apply {
            hint = context.getString(R.string.sleep_timer_custom_hint)
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
        }
        root.addView(customInput)

        val scroll = ScrollView(context).apply { addView(root) }
        val builder = AlertDialog.Builder(context)
            .setTitle(R.string.sleep_timer_title)
            .setView(scroll)
            .setPositiveButton(R.string.sleep_timer_set_btn, null)
            .setNegativeButton(R.string.presets_cancel_btn, null)

        if (timerState.isActive) {
            builder.setNeutralButton(R.string.sleep_timer_cancel_btn) { _, _ ->
                onCancelTimer()
            }
        }

        dialogRef = builder.create()
        dialogRef.setOnShowListener {
            dialogRef.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val mins = customInput.text?.toString()?.trim()?.toIntOrNull()
                if (mins == null || mins !in SleepTimerState.MIN_MINUTES..SleepTimerState.MAX_MINUTES) {
                    Toast.makeText(context, R.string.sleep_timer_invalid_toast, Toast.LENGTH_SHORT).show()
                } else {
                    onStartTimer(mins)
                    dialogRef.dismiss()
                }
            }
        }
        dialogRef.show()
    }
}
