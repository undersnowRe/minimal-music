package com.maxrave.kotlinytmusicscraper.extractor

import com.maxrave.kotlinytmusicscraper.models.response.PlayerResponse
import com.maxrave.kotlinytmusicscraper.models.response.PlayerResponse.StreamingData.Format
import io.ktor.http.URLProtocol
import io.ktor.http.Url

/** A refusal is terminal for this request. Never retry it as another account or client. */
class PlaybackUnavailable internal constructor(val status: String) : Exception(status)

internal fun PlayerResponse.requirePlayable(videoId: String) {
    val status = playabilityStatus.status
    if (status != "OK") {
        val code = status.takeIf { it.matches(Regex("[A-Z_]{1,48}")) } ?: "UNAVAILABLE"
        throw PlaybackUnavailable(code)
    }
    if (videoDetails != null && videoDetails.videoId != videoId) throw PlaybackUnavailable("WRONG_TRACK")
}

internal fun String.isMediaUrl(): Boolean =
    runCatching {
        val url = Url(this)
        startsWith("https://") && url.protocol == URLProtocol.HTTPS && url.port == 443 &&
            url.user == null && url.password == null && none { it.isWhitespace() || it == '\\' } &&
            (url.host == "googlevideo.com" || url.host.endsWith(".googlevideo.com"))
    }.getOrDefault(false)

/** Only match formats offered for this account. Preserve different URLs for a retry of the same itag. */
internal fun List<Format>.resolveUrls(
    extracted: List<Pair<Int, String>>,
    language: String?,
    preferAlternate: Boolean,
): List<Format> {
    val lookup = extracted.groupBy({ it.first }, { it.second })
    return flatMap { format ->
        val direct = format.url?.takeIf { it.isMediaUrl() }
        val alternate = lookup[format.itag].orEmpty().firstOrNull { it.isMediaUrl() }
        val urls = if (preferAlternate) listOfNotNull(alternate, direct) else listOfNotNull(direct, alternate)
        urls.distinct().map { url ->
            format.copy(url = url, contentLength = contentLengthOf(url) ?: format.contentLength.takeIf { url == direct })
        }
    }.distinctBy { it.itag to it.url }
        .sortedBy { if (it.isAudio) audioTrackRank(it.url.orEmpty(), language) else 1 }
}
