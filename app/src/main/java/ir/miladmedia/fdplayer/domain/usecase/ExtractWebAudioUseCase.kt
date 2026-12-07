package ir.miladmedia.fdplayer.domain.usecase

import ir.miladmedia.fdplayer.domain.model.DownloadableAudio
import ir.miladmedia.fdplayer.domain.repository.DownloadRepository
import javax.inject.Inject

class ExtractWebAudioUseCase @Inject constructor(
    private val downloadRepository: DownloadRepository
) {
    suspend operator fun invoke(
        url: String,
        keywords: String = ""
    ): Result<List<DownloadableAudio>> {
        var trimmed = url.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("INVALID_URL"))
        }
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            if (trimmed.contains('.') && !trimmed.contains(' ')) {
                trimmed = "https://$trimmed"
            } else {
                return Result.failure(IllegalArgumentException("INVALID_URL"))
            }
        }
        return downloadRepository.extractAudioLinks(trimmed, keywords.trim())
    }
}
