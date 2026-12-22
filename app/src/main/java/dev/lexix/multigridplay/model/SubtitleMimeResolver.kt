package dev.lexix.multigridplay.model

object SubtitleMimeResolver {
    const val MIME_SUBRIP: String = "application/x-subrip"
    const val MIME_VTT: String = "text/vtt"
    const val MIME_SSA: String = "text/x-ssa"
    const val MIME_TTML: String = "application/ttml+xml"

    fun resolveMimeType(fileNameOrUri: String): String {
        val clean = fileNameOrUri
            .substringBefore('?')
            .substringBefore('#')
            .lowercase()

        return when {
            clean.endsWith(".vtt") -> MIME_VTT
            clean.endsWith(".ass") || clean.endsWith(".ssa") -> MIME_SSA
            clean.endsWith(".ttml") || clean.endsWith(".dfxp") || clean.endsWith(".xml") -> MIME_TTML
            clean.endsWith(".srt") -> MIME_SUBRIP
            else -> MIME_SUBRIP
        }
    }
}
