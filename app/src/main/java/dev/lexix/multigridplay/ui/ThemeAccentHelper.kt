package dev.lexix.multigridplay.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.model.AccentTheme

/**
 * Resolves and applies live AccentTheme colors (#46) across pills and seekbars
 * without restarting the Activity or interrupting video playback.
 */
object ThemeAccentHelper {

    fun resolveAccentColor(context: Context, theme: AccentTheme): Int {
        return when (theme) {
            AccentTheme.NOTHING_RED -> ContextCompat.getColor(context, R.color.accent_red)
            AccentTheme.MONOCHROME -> Color.parseColor("#E5E5EA")
            AccentTheme.OCEAN_BLUE -> Color.parseColor("#2563EB")
            AccentTheme.EMERALD -> Color.parseColor("#10B981")
            AccentTheme.DYNAMIC -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ContextCompat.getColor(context, android.R.color.system_accent1_500)
                } else {
                    ContextCompat.getColor(context, R.color.accent_red)
                }
            }
        }
    }

    fun resolveOnAccentTextColor(theme: AccentTheme): Int {
        return if (theme == AccentTheme.MONOCHROME) Color.parseColor("#111113") else Color.parseColor("#F5F5F7")
    }

    fun applyPillState(view: View, active: Boolean, theme: AccentTheme) {
        if (!active) {
            view.setBackgroundResource(R.drawable.bg_pill_inactive)
            if (view is TextView) {
                view.setTextColor(ContextCompat.getColor(view.context, R.color.text_primary))
            }
            return
        }
        val density = view.resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 16f * density
            setColor(resolveAccentColor(view.context, theme))
        }
        view.background = bg
        if (view is TextView) {
            view.setTextColor(resolveOnAccentTextColor(theme))
        }
    }
}
