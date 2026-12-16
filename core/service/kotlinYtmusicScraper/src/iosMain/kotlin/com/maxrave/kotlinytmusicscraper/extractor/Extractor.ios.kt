package com.maxrave.kotlinytmusicscraper.extractor

import com.maxrave.domain.manager.YouTubeSession
import com.maxrave.kotlinytmusicscraper.models.SongItem
import com.maxrave.kotlinytmusicscraper.models.response.DownloadProgress

actual class Extractor {
    actual fun playerTimestamp(videoId: String): Int? = null

    actual fun resolveSessionAudio(videoId: String, formats: List<com.maxrave.kotlinytmusicscraper.models.response.PlayerResponse.StreamingData.Format>): List<Pair<Int, String>> = emptyList()

    actual fun init() {
    }

    actual fun newPipePlayer(videoId: String, preferAlternate: Boolean, session: YouTubeSession?): List<Pair<Int, String>> = emptyList()

    actual fun liveHlsUrl(videoId: String): String? = null

    actual fun mergeAudioVideoDownload(filePath: String): DownloadProgress = DownloadProgress.failed("Not supported on iOS")

    actual fun saveAudioWithThumbnail(
        filePath: String,
        track: SongItem,
    ): DownloadProgress = DownloadProgress.failed("Not supported on iOS")
}
