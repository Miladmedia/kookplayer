package ir.miladmedia.fdplayer.domain.model

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val contentUri: String,
    val albumArtUri: String?,
    val displayName: String,
    val relativePath: String = "",
    val sizeBytes: Long = 0L
) {
    /** Human-readable folder name, e.g. "Music/Rock" -> "Rock". */
    val folderName: String
        get() = relativePath.trimEnd('/').substringAfterLast('/').ifBlank { "Other" }
}
