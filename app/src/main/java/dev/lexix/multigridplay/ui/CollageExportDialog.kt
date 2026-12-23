package dev.lexix.multigridplay.ui

import android.content.Context
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import dev.lexix.multigridplay.R

/**
 * Progress dialog for offline Media3 MP4 collage export (#33) with live cancel support.
 */
class CollageExportDialog(
    private val context: Context,
    private val onCancelRequested: () -> Unit
) {
    private val statusView: TextView
    private val progressBar: ProgressBar
    private val dialog: AlertDialog

    init {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }

        statusView = TextView(context).apply {
            text = context.getString(R.string.export_starting)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            textSize = 13f
            setPadding(0, 0, 0, dp(10))
        }
        progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            isIndeterminate = true
        }
        root.addView(statusView)
        root.addView(progressBar)

        dialog = AlertDialog.Builder(context)
            .setTitle(R.string.export_dialog_title)
            .setView(root)
            .setCancelable(false)
            .setNegativeButton(R.string.export_cancel) { _, _ ->
                onCancelRequested()
            }
            .create()
    }

    fun show() {
        dialog.show()
    }

    fun updateProgress(percent: Int) {
        progressBar.isIndeterminate = false
        progressBar.progress = percent.coerceIn(0, 100)
        statusView.text = context.getString(R.string.export_progress_format, percent.coerceIn(0, 100))
    }

    fun dismiss() {
        if (dialog.isShowing) {
            dialog.dismiss()
        }
    }
}
