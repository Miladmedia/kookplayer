package ir.miladmedia.fdplayer.data.repository

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.miladmedia.fdplayer.data.worker.AudioDownloadWorker
import ir.miladmedia.fdplayer.domain.model.DownloadStatus
import ir.miladmedia.fdplayer.domain.model.DownloadableAudio
import ir.miladmedia.fdplayer.domain.model.Track
import ir.miladmedia.fdplayer.domain.repository.AudioRepository
import ir.miladmedia.fdplayer.domain.repository.DownloadRepository
import ir.miladmedia.fdplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val audioRepository: AudioRepository
) : DownloadRepository {

    private val _downloads = MutableStateFlow<List<DownloadableAudio>>(emptyList())

    private val audioExtensions = setOf("mp3", "m4a", "aac", "ogg", "wav", "flac", "opus")
    private val inlineAudioRegex = Regex(
        """https?://[^\s"'<>\\]+\.(mp3|m4a|flac|ogg|wav|aac|opus)(\?[^\s"'<>\\]*)?""",
        RegexOption.IGNORE_CASE
    )

    override fun observeDownloads(): Flow<List<DownloadableAudio>> = _downloads.asStateFlow()

    override suspend fun extractAudioLinks(
        pageUrl: String,
        keywords: String
    ): Result<List<DownloadableAudio>> = withContext(Dispatchers.IO) {
        try {
            if (isDirectAudioUrl(pageUrl)) {
                val item = buildAudioItem(pageUrl, null, null)
                _downloads.value = listOf(item)
                return@withContext Result.success(listOf(item))
            }

            val keywordTerms = parseKeywords(keywords)
            val foundMap = linkedMapOf<String, DownloadableAudio>()

            val mainHtml = fetchHtml(pageUrl)
                ?: return@withContext Result.failure(IllegalStateException("HTTP_FETCH_FAILED"))
            val mainDoc = Jsoup.parse(mainHtml, pageUrl)
            collectAudioFromDocument(mainDoc, mainHtml, foundMap)

            // If keywords are provided, crawl site search + relevant internal pages
            if (keywordTerms.isNotEmpty()) {
                val baseUri = Uri.parse(pageUrl)
                val baseHost = baseUri.host?.lowercase().orEmpty()
                val candidatePages = linkedSetOf<String>()

                // 1. Discover site search URL from form or standard query param
                buildSiteSearchUrl(mainDoc, pageUrl, keywords)?.let { searchUrl ->
                    candidatePages.add(searchUrl)
                }

                // 2. Discover internal links whose anchor text, title, or URL matches any keyword
                val scoredLinks = mainDoc.select("a[href]").mapNotNull { el ->
                    val absUrl = el.absUrl("href").trim()
                    if (absUrl.isBlank() || isDirectAudioUrl(absUrl)) return@mapNotNull null
                    val linkHost = Uri.parse(absUrl).host?.lowercase().orEmpty()
                    if (linkHost.isNotBlank() && baseHost.isNotBlank() && linkHost != baseHost) {
                        return@mapNotNull null
                    }
                    if (!absUrl.startsWith("http", ignoreCase = true)) return@mapNotNull null
                    val haystack = normalizePersian("${el.text()} ${el.attr("title")} ${el.attr("aria-label")} $absUrl")
                    val score = keywordTerms.count { haystack.contains(it) }
                    if (score > 0) absUrl to score else null
                }.sortedByDescending { it.second }.take(MAX_SUBPAGE_CRAWL)

                scoredLinks.forEach { candidatePages.add(it.first) }

                // Also inspect search results page's top links if a search page was generated
                val semaphore = Semaphore(3)
                coroutineScope {
                    candidatePages.take(MAX_SUBPAGE_CRAWL + 1).map { subUrl ->
                        async<Unit> {
                            semaphore.withPermit {
                                val subHtml = fetchHtml(subUrl) ?: return@withPermit
                                val subDoc = Jsoup.parse(subHtml, subUrl)
                                val subItems = linkedMapOf<String, DownloadableAudio>()
                                collectAudioFromDocument(subDoc, subHtml, subItems)
                                // If search page itself only had links to track pages, follow top 3
                                if (subItems.isEmpty()) {
                                    val nestedLinks = subDoc.select("a[href]").mapNotNull { el ->
                                        val nestedUrl = el.absUrl("href").trim()
                                        if (nestedUrl.isBlank() || isDirectAudioUrl(nestedUrl)) return@mapNotNull null
                                        val nh = Uri.parse(nestedUrl).host?.lowercase().orEmpty()
                                        if (nh != baseHost) return@mapNotNull null
                                        val h = normalizePersian("${el.text()} ${el.attr("title")} $nestedUrl")
                                        val s = keywordTerms.count { h.contains(it) }
                                        if (s > 0) nestedUrl to s else null
                                    }.sortedByDescending { it.second }.take(3)
                                    for ((nestedUrl, _) in nestedLinks) {
                                        val nhHtml = fetchHtml(nestedUrl) ?: continue
                                        val nhDoc = Jsoup.parse(nhHtml, nestedUrl)
                                        collectAudioFromDocument(nhDoc, nhHtml, subItems)
                                    }
                                }
                                synchronized(foundMap) {
                                    subItems.forEach { (k, v) ->
                                        foundMap.putIfAbsent(k, v)
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
            }

            val allExtracted = foundMap.values.toList()
            val finalResults = if (keywordTerms.isEmpty()) {
                allExtracted
            } else {
                val matched = allExtracted.mapNotNull { item ->
                    val haystack = normalizePersian(
                        "${item.title} ${item.description.orEmpty()} ${item.fileName} ${item.url}"
                    )
                    val score = keywordTerms.count { haystack.contains(it) }
                    if (score > 0) item to score else null
                }.sortedByDescending { it.second }.map { it.first }
                // If strict keyword match found results, return them; otherwise return all found on matched pages
                matched.ifEmpty { allExtracted }
            }

            val enriched = enrichWithLibraryDuplicateCheck(finalResults)
            _downloads.value = enriched
            Result.success(enriched)
        } catch (e: Exception) {
            AppLog.e("DownloadRepo", "extractAudioLinks failed", e)
            Result.failure(e)
        }
    }

    private fun fetchHtml(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; KookPlayer/1.1.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()

            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.startsWith("audio/")) return null
                resp.body?.string()
            }
        } catch (e: Exception) {
            AppLog.e("DownloadRepo", "fetchHtml failed for $url", e)
            null
        }
    }

    private fun collectAudioFromDocument(
        doc: Document,
        rawHtml: String,
        foundMap: MutableMap<String, DownloadableAudio>
    ) {
        val pageHeading = doc.selectFirst("h1, h2, title")?.text()?.trim()

        // 1. Standard & data-attribute audio elements
        val selectors = "a[href], audio[src], source[src], video[src], [data-src], [data-audio], [data-url], [data-mp3], [data-file], [data-download]"
        doc.select(selectors).forEach { element ->
            val candidates = listOf(
                element.absUrl("href"),
                element.absUrl("src"),
                element.absUrl("data-src"),
                element.absUrl("data-audio"),
                element.absUrl("data-url"),
                element.absUrl("data-mp3"),
                element.absUrl("data-file"),
                element.absUrl("data-download")
            ).filter { it.isNotBlank() }

            for (rawLink in candidates) {
                if (isDirectAudioUrl(rawLink) && !foundMap.containsKey(rawLink)) {
                    val label = extractElementLabel(element)
                    val contextDesc = extractContextDescription(element, pageHeading)
                    foundMap[rawLink] = buildAudioItem(rawLink, label, contextDesc)
                }
            }
        }

        // 2. Regex fallback for audio URLs inside scripts / JSON-LD
        inlineAudioRegex.findAll(rawHtml).forEach { match ->
            val rawLink = match.value.trim()
            if (isDirectAudioUrl(rawLink) && !foundMap.containsKey(rawLink)) {
                foundMap[rawLink] = buildAudioItem(rawLink, pageHeading, pageHeading)
            }
        }
    }

    private fun buildSiteSearchUrl(doc: Document, pageUrl: String, keywords: String): String? {
        val encoded = URLEncoder.encode(keywords.trim(), StandardCharsets.UTF_8.name())
        val searchForm = doc.select("form").firstOrNull { form ->
            val role = form.attr("role").lowercase()
            val cls = form.className().lowercase()
            val action = form.attr("action").lowercase()
            role == "search" || cls.contains("search") || action.contains("search") ||
                form.select("input[name=s], input[name=q], input[name=search], input[name=keyword]").isNotEmpty()
        }
        if (searchForm != null) {
            val actionUrl = searchForm.absUrl("action").ifBlank { pageUrl }
            val inputName = searchForm.selectFirst("input[name=s], input[name=q], input[name=search], input[name=keyword], input[type=search], input[type=text]")
                ?.attr("name")
                ?.ifBlank { "s" } ?: "s"
            val sep = if (actionUrl.contains('?')) '&' else '?'
            return "$actionUrl${sep}$inputName=$encoded"
        }
        val uri = Uri.parse(pageUrl)
        val origin = "${uri.scheme}://${uri.host}"
        return "$origin/?s=$encoded"
    }

    private fun extractElementLabel(element: Element): String? {
        val text = element.text().trim()
        if (text.length in 2..90 && !text.startsWith("http", ignoreCase = true)) return text
        val title = element.attr("title").trim()
        if (title.length in 2..90) return title
        val aria = element.attr("aria-label").trim()
        if (aria.length in 2..90) return aria
        return null
    }

    private fun extractContextDescription(element: Element, pageHeading: String?): String? {
        val parentText = element.parent()?.text()?.trim()?.take(140)
        val nearbyHeading = element.parents()
            .firstOrNull { it.selectFirst("h1, h2, h3, h4") != null }
            ?.selectFirst("h1, h2, h3, h4")
            ?.text()
            ?.trim()
        return nearbyHeading ?: parentText ?: pageHeading
    }

    private fun parseKeywords(keywords: String): List<String> {
        return normalizePersian(keywords)
            .split(Regex("""[\s,،;]+"""))
            .map { it.trim() }
            .filter { it.length >= 2 }
    }

    private fun normalizePersian(input: String): String {
        return input.lowercase()
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('ة', 'ه')
            .replace('أ', 'ا')
            .replace('إ', 'ا')
    }

    override fun enqueueDownload(item: DownloadableAudio) {
        if (item.isDuplicateInLibrary || item.status == DownloadStatus.DUPLICATE) return
        val workRequest = OneTimeWorkRequestBuilder<AudioDownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setInputData(
                workDataOf(
                    AudioDownloadWorker.KEY_ID to item.id,
                    AudioDownloadWorker.KEY_URL to item.url,
                    AudioDownloadWorker.KEY_FILE_NAME to item.fileName
                )
            )
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "kook_download_${item.id}",
            ExistingWorkPolicy.KEEP,
            workRequest
        )
    }

    override fun enqueueAll(items: List<DownloadableAudio>) {
        items.filter {
            !it.isDuplicateInLibrary &&
                (it.status == DownloadStatus.IDLE || it.status == DownloadStatus.FAILED)
        }.forEach { enqueueDownload(it) }
    }

    override fun updateItemState(
        id: String,
        progress: Float,
        status: DownloadStatus,
        error: String?
    ) {
        _downloads.update { list ->
            list.map { item ->
                if (item.id == id) {
                    item.copy(progress = progress, status = status, errorMessage = error)
                } else {
                    item
                }
            }
        }
    }

    private suspend fun enrichWithLibraryDuplicateCheck(
        items: List<DownloadableAudio>
    ): List<DownloadableAudio> = coroutineScope {
        if (items.isEmpty()) return@coroutineScope items
        val libraryTracks = audioRepository.observeTracks().first().ifEmpty {
            audioRepository.refreshTracks()
        }
        val semaphore = Semaphore(4)
        items.map { item ->
            async {
                semaphore.withPermit {
                    val remoteSize = fetchContentLength(item.url)
                    val isDup = isMatchInLibrary(item.fileName, remoteSize, libraryTracks)
                    item.copy(
                        sizeBytes = remoteSize,
                        isDuplicateInLibrary = isDup,
                        status = if (isDup) DownloadStatus.DUPLICATE else item.status
                    )
                }
            }
        }.awaitAll()
    }

    private fun fetchContentLength(url: String): Long {
        return try {
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "Mozilla/5.0 (Android; KookPlayer/1.1.0)")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return -1L
                resp.header("Content-Length")?.toLongOrNull() ?: -1L
            }
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun isMatchInLibrary(
        fileName: String,
        remoteSize: Long,
        libraryTracks: List<Track>
    ): Boolean {
        if (libraryTracks.isEmpty()) return false
        val normTarget = normalizeAudioFileName(fileName)
        if (normTarget.isBlank()) return false
        return libraryTracks.any { track ->
            val normLib = normalizeAudioFileName(track.displayName)
            val nameMatches = normLib == normTarget
            val sizeMatches = when {
                remoteSize > 0L && track.sizeBytes > 0L ->
                    kotlin.math.abs(track.sizeBytes - remoteSize) <= 2048L
                else -> true
            }
            nameMatches && sizeMatches
        }
    }

    private fun normalizeAudioFileName(name: String): String {
        val base = name.substringBeforeLast('.').lowercase()
            .replace(Regex("[^a-z0-9\u0600-\u06FF]+"), "")
        val ext = name.substringAfterLast('.', "").lowercase()
        return if (ext.isNotBlank()) "$base.$ext" else base
    }

    private fun isDirectAudioUrl(url: String): Boolean {
        val path = Uri.parse(url).path?.lowercase().orEmpty()
        val ext = path.substringAfterLast('.', "")
        return ext in audioExtensions
    }

    private fun buildAudioItem(
        url: String,
        linkLabel: String?,
        description: String?
    ): DownloadableAudio {
        val rawLastSegment = Uri.parse(url).lastPathSegment.orEmpty()
        val decodedName = try {
            URLDecoder.decode(rawLastSegment, StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            rawLastSegment
        }.ifBlank { "audio_${System.currentTimeMillis()}.mp3" }

        val ext = decodedName.substringAfterLast('.', "mp3").uppercase()
        val cleanTitle = linkLabel
            ?.takeIf { it.length in 2..90 && !it.startsWith("http", ignoreCase = true) }
            ?: decodedName.substringBeforeLast('.')

        val cleanDesc = description
            ?.takeIf { it.isNotBlank() && it != cleanTitle }
            ?.take(120)

        return DownloadableAudio(
            id = UUID.nameUUIDFromBytes(url.toByteArray()).toString(),
            url = url,
            fileName = decodedName,
            title = cleanTitle,
            description = cleanDesc,
            formatBadge = ext
        )
    }

    companion object {
        private const val MAX_SUBPAGE_CRAWL = 6
    }
}
