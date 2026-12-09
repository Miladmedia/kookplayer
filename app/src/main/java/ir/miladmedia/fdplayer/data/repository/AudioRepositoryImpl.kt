package ir.miladmedia.fdplayer.data.repository

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.miladmedia.fdplayer.R
import ir.miladmedia.fdplayer.domain.model.Track
import ir.miladmedia.fdplayer.domain.repository.AudioRepository
import ir.miladmedia.fdplayer.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository
) : AudioRepository {

    private val _rawTracks = MutableStateFlow<List<Track>>(emptyList())

    override fun observeTracks(): Flow<List<Track>> = combine(
        _rawTracks,
        settingsRepository.observePreferences()
    ) { tracks, prefs ->
        filterIgnoredFolders(tracks, prefs.ignoredFolders)
    }

    override suspend fun refreshTracks(): List<Track> = withContext(Dispatchers.IO) {
        if (!hasAudioPermission()) {
            _rawTracks.value = emptyList()
            return@withContext emptyList()
        }

        val candidates = mutableListOf<Track>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.SIZE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Audio.Media.DATA)
            }
        }.toTypedArray()

        val selection = buildString {
            append("${MediaStore.Audio.Media.IS_MUSIC} != 0")
            append(" AND ${MediaStore.Audio.Media.DURATION} > $MIN_MUSIC_DURATION_MS")
            append(" AND ${MediaStore.Audio.Media.IS_RINGTONE} == 0")
            append(" AND ${MediaStore.Audio.Media.IS_ALARM} == 0")
            append(" AND ${MediaStore.Audio.Media.IS_NOTIFICATION} == 0")
        }
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        val unknownArtistLabel = context.getString(R.string.unknown_artist)

        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            }

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val rawTitle = cursor.getString(titleCol)?.trim().orEmpty()
                val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                val duration = cursor.getLong(durationCol)
                if (duration <= MIN_MUSIC_DURATION_MS) continue

                val displayName = cursor.getString(displayNameCol)?.trim().orEmpty()
                val albumId = cursor.getLong(albumIdCol)
                val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                val albumName = if (albumCol >= 0) {
                    cursor.getString(albumCol)?.trim().orEmpty()
                } else {
                    ""
                }

                val rawPath = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                val relativePath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    rawPath
                } else {
                    rawPath.substringBeforeLast('/', "")
                }

                if (isPhotoOrVideoFolder(relativePath)) continue

                val resolvedTitle = rawTitle.ifBlank {
                    displayName.substringBeforeLast('.').ifBlank { "Track $id" }
                }
                val resolvedArtist = if (rawArtist.isBlank() || rawArtist.equals("<unknown>", ignoreCase = true)) {
                    unknownArtistLabel
                } else {
                    rawArtist
                }

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id
                ).toString()

                val albumArtUri = if (albumId > 0L) {
                    ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    ).toString()
                } else {
                    null
                }

                candidates.add(
                    Track(
                        id = id,
                        title = resolvedTitle,
                        artist = resolvedArtist,
                        album = albumName.ifBlank { resolvedTitle },
                        albumId = albumId,
                        durationMs = duration,
                        contentUri = contentUri,
                        albumArtUri = albumArtUri,
                        displayName = displayName,
                        relativePath = relativePath,
                        sizeBytes = sizeBytes
                    )
                )
            }
        }

        val deduplicated = deduplicateTracks(candidates)
        _rawTracks.value = deduplicated
        val ignored = settingsRepository.observePreferences().first().ignoredFolders
        filterIgnoredFolders(deduplicated, ignored)
    }

    override suspend fun getTracksByIds(ids: List<Long>): List<Track> {
        val current = _rawTracks.value.ifEmpty { refreshTracks() }
        val byId = current.associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    private fun deduplicateTracks(tracks: List<Track>): List<Track> {
        val seenByMeta = HashMap<String, Track>(tracks.size)
        val seenByFileAndSize = HashSet<String>(tracks.size)
        val result = ArrayList<Track>(tracks.size)

        for (track in tracks) {
            val normTitle = normalizeText(track.title)
            val normArtist = normalizeText(track.artist)
            val durationBucket = track.durationMs / 2000L
            val metaKey = "$normTitle|$normArtist|$durationBucket"

            val normFile = normalizeFileName(track.displayName)
            val fileSizeKey = if (track.sizeBytes > 0L && normFile.isNotBlank()) {
                "$normFile|${track.sizeBytes}"
            } else {
                null
            }

            if (fileSizeKey != null && !seenByFileAndSize.add(fileSizeKey)) {
                continue
            }
            val existing = seenByMeta[metaKey]
            if (existing != null) {
                // Keep existing unless the new one is strictly better (has artwork & existing doesn't)
                if (existing.albumArtUri == null && track.albumArtUri != null) {
                    val idx = result.indexOf(existing)
                    if (idx >= 0) {
                        result[idx] = track
                        seenByMeta[metaKey] = track
                    }
                }
                continue
            }
            seenByMeta[metaKey] = track
            result.add(track)
        }
        return result
    }

    private fun normalizeText(input: String): String {
        return input.lowercase()
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace(Regex("""\s*\(\d+\)\s*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun normalizeFileName(name: String): String {
        val base = name.substringBeforeLast('.').lowercase()
            .replace(Regex("""\s*\(\d+\)\s*$"""), "")
            .trim()
        val ext = name.substringAfterLast('.', "").lowercase()
        return if (ext.isNotBlank()) "$base.$ext" else base
    }

    private fun filterIgnoredFolders(tracks: List<Track>, ignoredFolders: Set<String>): List<Track> {
        if (ignoredFolders.isEmpty()) return tracks
        val normalizedIgnored = ignoredFolders.map { it.trim('/').lowercase() }.toSet()
        return tracks.filter { track ->
            val rel = track.relativePath.trim('/').lowercase()
            val folder = track.folderName.trim('/').lowercase()
            rel !in normalizedIgnored && folder !in normalizedIgnored
        }
    }

    private fun isPhotoOrVideoFolder(relativePath: String): Boolean {
        val lower = relativePath.trim('/').lowercase()
        if (lower.isEmpty()) return false
        val segments = lower.split('/')
        return segments.any { it in DEFAULT_EXCLUDED_SEGMENTS } ||
            DEFAULT_EXCLUDED_PREFIXES.any { lower.startsWith(it) }
    }

    private fun hasAudioPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    companion object {
        private const val MIN_MUSIC_DURATION_MS = 60_000L

        private val DEFAULT_EXCLUDED_SEGMENTS = setOf(
            "dcim",
            "pictures",
            "movies",
            "videos",
            "camera",
            "screenshots",
            "screenrecordings",
            "whatsapp images",
            "whatsapp video",
            "whatsapp animated gifs",
            "telegram video",
            "telegram images",
            "instagram",
            "snapchat",
            "tiktok"
        )

        private val DEFAULT_EXCLUDED_PREFIXES = listOf(
            "dcim/",
            "pictures/",
            "movies/",
            "videos/",
            "android/media/com.whatsapp/whatsapp/media/whatsapp video",
            "android/media/com.whatsapp/whatsapp/media/whatsapp images"
        )
    }
}
