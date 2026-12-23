package dev.lexix.multigridplay.ui

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

/**
 * Extracts video URIs from Android Share Sheet (ACTION_SEND / ACTION_SEND_MULTIPLE)
 * and View intents (#25), and safely acquires persistable SAF read permissions (#27/#28).
 */
object IntentMediaExtractor {

    fun extractVideoUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                listOfNotNull(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.filterNotNull()
                    ?: emptyList()
            }
            Intent.ACTION_VIEW -> {
                listOfNotNull(intent.data)
            }
            else -> emptyList()
        }
    }

    fun takePersistableReadPermission(contentResolver: ContentResolver, uri: Uri) {
        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
