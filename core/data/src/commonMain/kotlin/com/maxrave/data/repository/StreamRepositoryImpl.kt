package com.maxrave.data.repository

import com.maxrave.common.ITAG
import com.maxrave.common.MERGING_DATA_TYPE
import com.maxrave.common.QUALITY
import com.maxrave.common.VIDEO_QUALITY
import com.maxrave.data.db.datasource.LocalDataSource
import com.maxrave.data.mapping.toSponsorSkipSegments
import com.maxrave.data.mapping.toTrack
import com.maxrave.domain.data.entities.NewFormatEntity
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.data.model.mediaService.SponsorSkipSegments
import com.maxrave.domain.data.player.LiveStreamRegistry
import com.maxrave.domain.extension.isBefore
import com.maxrave.domain.extension.now
import com.maxrave.domain.extension.plusSeconds
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.repository.StreamRepository
import com.maxrave.domain.utils.Resource
import com.maxrave.kotlinytmusicscraper.YouTube
import com.maxrave.kotlinytmusicscraper.extractor.PlaybackUnavailable
import com.maxrave.kotlinytmusicscraper.models.MediaType
import com.maxrave.kotlinytmusicscraper.models.response.PlayerResponse
import com.maxrave.logger.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal class StreamRepositoryImpl(
    private val localDataSource: LocalDataSource,
    private val youTube: YouTube,
) : StreamRepository {
    // A real player error should not immediately resolve through the same failed extractor.
    // The one-shot hints are bounded, and consumed only by playback, not downloads.
    private val recoveryLock = Mutex()
    private val recoveryIds = linkedSetOf<String>()

    private fun rankedAudio(response: PlayerResponse, itag: Int?): List<PlayerResponse.StreamingData.Format> {
        val formats = (response.streamingData?.formats.orEmpty() + response.streamingData?.adaptiveFormats.orEmpty())
            .filter { it.url?.startsWith("https://") == true &&
                (it.isAudio || (it.mimeType.startsWith("video/mp4") &&
                    (it.audioChannels ?: 0) > 0 && it.mimeType.contains("mp4a", ignoreCase = true))) }
        val twin = ITAG.highQualityTwinOf(itag)
        return formats.sortedWith(
            compareBy<PlayerResponse.StreamingData.Format> {
                when {
                    !it.isAudio -> 3
                    it.itag == itag -> 0
                    twin != null && it.itag == twin -> 1
                    else -> 2
                }
            }.thenByDescending { it.bitrate }
        ).distinctBy { it.url }
    }

    override suspend fun insertNewFormat(newFormat: NewFormatEntity) =
        withContext(Dispatchers.IO) {
            localDataSource.insertNewFormat(newFormat)
        }

    override fun getNewFormat(videoId: String): Flow<NewFormatEntity?> = flow { emit(localDataSource.getNewFormat(videoId)) }.flowOn(Dispatchers.IO)

    override suspend fun getFormatFlow(videoId: String) = localDataSource.getNewFormatAsFlow(videoId)

    override fun getExtractSource(videoId: String): String? = youTube.getExtractSource(videoId)

    override suspend fun updateFormat(videoId: String) {
        val version = youTube.sessionVersion
        localDataSource.getNewFormat(videoId)?.let { oldFormat ->
            Logger.d("Stream", "oldFormatExpired: ${oldFormat.expiredTime}")
            Logger.d("Stream", "now: ${now()}")
            Logger.d("Stream", "isExpired: ${oldFormat.expiredTime.isBefore(now())}")
            if (oldFormat.expiredTime.isBefore(now())) {
                youTube
                    .player(videoId)
                    .onSuccess { triple ->
                        val response = triple.second
                        localDataSource.updateNewFormat(
                            oldFormat,
                            oldFormat.copy(
                                // Tracking refresh must not extend the validity of an old media URL.
                                playbackTrackingVideostatsPlaybackUrl =
                                    response.playbackTracking?.videostatsPlaybackUrl?.baseUrl?.replace(
                                        "https://s.youtube.com",
                                        "https://music.youtube.com",
                                    ),
                                playbackTrackingAtrUrl =
                                    response.playbackTracking?.atrUrl?.baseUrl?.replace(
                                        "https://s.youtube.com",
                                        "https://music.youtube.com",
                                    ),
                                playbackTrackingVideostatsWatchtimeUrl =
                                    response.playbackTracking?.videostatsWatchtimeUrl?.baseUrl?.replace(
                                        "https://s.youtube.com",
                                        "https://music.youtube.com",
                                    ),
                                cpn = triple.first,
                            ),
                        ) { version == youTube.sessionVersion }
                    }.onFailure { throwable ->
                        if (throwable is kotlinx.coroutines.CancellationException) throw throwable
                        Logger.e("UpdateFormat", "Error: ${throwable::class.simpleName}")
                    }
            }
        }
    }

    override fun getStream(
        dataStoreManager: DataStoreManager,
        videoId: String,
        isDownloading: Boolean,
        isVideo: Boolean,
        muxed: Boolean,
    ): Flow<String?> =
        flow {
            val itag =
                if (isDownloading) {
                    QUALITY.itagOf(dataStoreManager.downloadQuality.first())
                } else {
                    QUALITY.itagOf(dataStoreManager.quality.first())
                }
            val videoItag =
                if (!muxed) {
                    VIDEO_QUALITY.itags.getOrNull(
                        VIDEO_QUALITY.items.indexOf(
                            if (isDownloading) {
                                dataStoreManager.videoDownloadQuality.first()
                            } else {
                                dataStoreManager.videoQuality.first()
                            },
                        ),
                    )
                        ?: ITAG.VIDEO_360P
                } else {
                    ITAG.MUXED_360P
                }
            val preferredLanguage = dataStoreManager.preferredAudioLanguage.first()
            val verifyAudio = !isDownloading && !muxed && !isVideo
            val allowRecovery = !isDownloading && !muxed
            val recoveryId = if (isVideo) "${MERGING_DATA_TYPE.VIDEO}$videoId" else videoId
            val preferAlternate = allowRecovery && recoveryLock.withLock { recoveryIds.remove(recoveryId) }
            val sessionVersion = youTube.sessionVersion
            val rejectedUrls = mutableSetOf<String>()
            if (preferAlternate) {
                val old = localDataSource.getNewFormat(recoveryId)
                (if (isVideo) old?.videoUrl else old?.audioUrl)?.let { rejectedUrls.add(it) }
            }

            suspend fun probeAudio(response: PlayerResponse): PlayerResponse.StreamingData.Format? {
                val candidates = rankedAudio(response, itag).filter { it.url !in rejectedUrls }
                // If only the direct URL was tried, allow the normal signed lookup
                // to find this same quality before dropping to a lower bitrate.
                for (candidate in candidates.take(if (response.directAudioOnly) 1 else 3)) {
                    val url = candidate.url ?: continue
                    val rejected = withTimeoutOrNull(2000L) { youTube.is403Url(url) }
                    Logger.d("Stream", "$videoId: requested itag=$itag, candidate=${candidate.itag}, bitrate=${candidate.bitrate}, range=${if (rejected == true) "rejected" else if (rejected == null) "timeout" else "not rejected"}")
                    if (rejected != true) return candidate
                    rejectedUrls.add(url)
                }
                return null
            }

            var playerResult = youTube.player(
                videoId,
                noLogIn = muxed,
                preferredAudioLanguage = preferredLanguage,
                preferAlternate = preferAlternate,
                directAudioItag = itag.takeIf { verifyAudio && !preferAlternate },
            )
            val initialResult = playerResult
            val initialResponse = initialResult.getOrNull()?.second
            var selectedAudio = if (verifyAudio && initialResponse != null && initialResponse.videoDetails?.isLive != true) {
                probeAudio(initialResponse)
            } else null
            val initialError = initialResult.exceptionOrNull()
            if (initialError is kotlinx.coroutines.CancellationException) throw initialError

            if (initialError is PlaybackUnavailable) {
                Logger.w("Stream", "$videoId: playback unavailable (${initialError.status})")
                emit(null)
                return@flow
            }
            if (sessionVersion != youTube.sessionVersion) {
                emit(null)
                return@flow
            }
            if (allowRecovery && (initialResult.isFailure ||
                    (verifyAudio && initialResponse != null && initialResponse.videoDetails?.isLive != true && selectedAudio == null))) {
                Logger.w("Stream", "$videoId: no usable initial stream, retrying once")
                val alternate = youTube.player(
                    videoId,
                    noLogIn = muxed,
                    preferredAudioLanguage = preferredLanguage,
                    preferAlternate = !preferAlternate && initialResponse?.directAudioOnly != true,
                )
                val alternateError = alternate.exceptionOrNull()
                if (alternateError is kotlinx.coroutines.CancellationException) throw alternateError
                if (alternateError is PlaybackUnavailable) {
                    Logger.w("Stream", "$videoId: playback unavailable (${alternateError.status})")
                    emit(null)
                    return@flow
                }
                if (alternate.isSuccess) {
                    playerResult = alternate
                    val response = alternate.getOrThrow().second
                    if (verifyAudio && response.videoDetails?.isLive != true) {
                        selectedAudio = probeAudio(response)
                    }
                }
                // If the bounded probes exhausted their budget, allow an untested authorized
                // audio rendition, but never intentionally select a URL already rejected.
                if (verifyAudio && selectedAudio == null && playerResult.getOrNull()?.second?.videoDetails?.isLive != true) {
                    val current = playerResult.getOrNull()?.second
                    selectedAudio = current?.let { response -> rankedAudio(response, itag).firstOrNull { it.url !in rejectedUrls } }
                    if (selectedAudio == null && initialResponse != null) {
                        selectedAudio = rankedAudio(initialResponse, itag).firstOrNull { it.url !in rejectedUrls }
                        if (selectedAudio != null) playerResult = initialResult
                    }
                }
            }
            playerResult.onSuccess { data ->
                    if (sessionVersion != youTube.sessionVersion) {
                        emit(null)
                        return@onSuccess
                    }
                    val response = data.second
                    val isLive = response.videoDetails?.isLive == true
                    LiveStreamRegistry.recordLiveStatus(videoId, isLive)
                    // The song row follows, so the LIVE badge and the download gate know too —
                    // including when a broadcast has ended and its recording downloads normally.
                    localDataSource.updateSongLiveStatus(videoId, isLive)
                    if (isLive && isDownloading) {
                        // Nothing to save: handing an endless HLS playlist to a downloader stores
                        // the playlist text as if it were the song. Emitting nothing fails the
                        // download where the caller resolves its URL.
                        Logger.i("Stream", "$videoId: live stream, refusing download")
                        return@onSuccess
                    }
                    if (isLive) {
                        // A live broadcast plays from its HLS playlist alone, so none of the itag
                        // choice below applies. Nothing about it goes into the format table either:
                        // the playlist URL is good for a few hours and the broadcast may be over by
                        // the next run, so every play resolves it afresh — and the players learn
                        // that it is live from LiveStreamRegistry, recorded just above.
                        val liveHlsUrl = response.streamingData?.hlsManifestUrl
                        Logger.i("Stream", "$videoId: live stream, HLS URL ${if (liveHlsUrl == null) "missing" else "found"}")
                        emit(liveHlsUrl)
                        return@onSuccess
                    }
                    Logger.d(
                        "Stream",
                        response.streamingData
                            ?.formats
                            ?.map { it.itag }
                            .toString() + " " +
                            response.streamingData
                                ?.adaptiveFormats
                                ?.map { it.itag }
                                .toString(),
                    )
                    val formatList = mutableListOf<PlayerResponse.StreamingData.Format>()
                    formatList.addAll(
                        response.streamingData?.formats?.filter { it.url.isNullOrEmpty().not() } ?: emptyList(),
                    )
                    formatList.addAll(
                        response.streamingData?.adaptiveFormats?.filter { it.url.isNullOrEmpty().not() }
                            ?: emptyList(),
                    )
                    val videos = formatList.filter { it.mimeType.startsWith("video/") && it.url !in rejectedUrls }
                    val videoFormat =
                        videos.find { it.itag == videoItag }
                            ?: videos.find { it.itag == ITAG.VIDEO_720P }
                            ?: videos.find { it.itag == ITAG.VIDEO_360P }
                            ?: videos.firstOrNull()
                    val audioFormat = if (verifyAudio) selectedAudio else rankedAudio(response, itag).firstOrNull()
                    var format =
                        if (isVideo) {
                            videoFormat
                        } else {
                            audioFormat
                        }
                    if (format == null && !muxed) {
                        Logger.e("Stream", "$videoId: no compatible ${if (isVideo) "video" else "audio"} format; available itags=${formatList.map { it.itag }}")
                        emit(null)
                        return@onSuccess
                    }
                    if (muxed) {
                        format = formatList
                            .filter {
                                val url = it.url
                                url != null && youTube.isManifestUrl(url)
                            }.maxByOrNull { it.width ?: 0 } ?: formatList.find { it.itag == videoItag }
                    }
                    // One line per resolved stream and never the URL: a googlevideo URL carries the
                    // listener's IP address.
                    Logger.i(
                        "Stream",
                        "$videoId: ${data.third}, itag ${format?.itag} ${format?.mimeType?.substringBefore(';')}" +
                            (if (muxed) ", HLS" else "") +
                            ", expires in ${response.streamingData?.expiresInSeconds}s",
                    )
                    val durationSecond = response.videoDetails?.lengthSeconds?.toIntOrNull()
                    // AutoMix metadata from Tidal. What an earlier lookup found is kept: it is never asked
                    // for again and never wiped by a failed lookup, which is what a 429 used to do on every
                    // re-resolution. Asked only while AutoMix (crossfade on Auto) is on, the one thing that
                    // uses it.
                    val stored = if (isVideo) null else localDataSource.getNewFormat(videoId)
                    var tidalBpm: Int? = stored?.bpm
                    var tidalMusicKey: String? = stored?.musicKey
                    var tidalKeyScale: String? = stored?.keyScale
                    val autoMixOn =
                        dataStoreManager.crossfadeEnabled.first() == DataStoreManager.TRUE &&
                            dataStoreManager.crossfadeDuration.first() == DataStoreManager.CROSSFADE_DURATION_AUTO
                    if (tidalBpm == null && autoMixOn && !isVideo && durationSecond != null && data.third == MediaType.Song) {
                        val title = response.videoDetails?.title ?: ""
                        val author = response.videoDetails?.author ?: ""
                        val q =
                            "$title $author"
                                .replace(
                                    Regex("\\((feat\\.|ft.|cùng với|con|mukana|com|avec|合作音乐人: ) "),
                                    " ",
                                ).replace(
                                    Regex("( và | & | и | e | und |, |和| dan)"),
                                    " ",
                                ).replace("  ", " ")
                                .replace(Regex("([()])"), "")
                                .replace(".", " ")
                                .replace("  ", " ")
                        Logger.d("Stream", "Search Tidal metadata for: $q")
                        withTimeoutOrNull(750L) {
                            youTube.searchTidalMetadata(q, durationSecond)
                                .onSuccess { metadata ->
                                    Logger.d("Stream", "Tidal metadata: $metadata")
                                    tidalBpm = metadata.bpm
                                    tidalMusicKey = metadata.musicKey
                                    tidalKeyScale = metadata.keyScale
                                }.onFailure {
                                    Logger.e("Stream", "Tidal metadata error: ${it.message}", it)
                                }
                        }
                    }
                    if (sessionVersion != youTube.sessionVersion) {
                        emit(null)
                        return@onSuccess
                    }
                    localDataSource.insertNewFormat(
                        NewFormatEntity(
                            videoId = recoveryId,
                            itag = format?.itag ?: itag,
                            mimeType =
                                Regex("""([^;]+);\s*codecs=["']([^"']+)["']""")
                                    .find(
                                        format?.mimeType ?: "",
                                    )?.groupValues
                                    ?.getOrNull(1) ?: format?.mimeType ?: "",
                            codecs =
                                Regex("""([^;]+);\s*codecs=["']([^"']+)["']""")
                                    .find(
                                        format?.mimeType ?: "",
                                    )?.groupValues
                                    ?.getOrNull(2) ?: format?.mimeType ?: "",
                            bitrate = format?.bitrate,
                            sampleRate = format?.audioSampleRate,
                            contentLength = format?.contentLength,
                            loudnessDb =
                                response.playerConfig
                                    ?.audioConfig
                                    ?.loudnessDb
                                    ?.toFloat(),
                            lengthSeconds = response.videoDetails?.lengthSeconds?.toIntOrNull(),
                            playbackTrackingVideostatsPlaybackUrl =
                                response.playbackTracking?.videostatsPlaybackUrl?.baseUrl?.replace(
                                    "https://s.youtube.com",
                                    "https://music.youtube.com",
                                ),
                            playbackTrackingAtrUrl =
                                response.playbackTracking?.atrUrl?.baseUrl?.replace(
                                    "https://s.youtube.com",
                                    "https://music.youtube.com",
                                ),
                            playbackTrackingVideostatsWatchtimeUrl =
                                response.playbackTracking?.videostatsWatchtimeUrl?.baseUrl?.replace(
                                    "https://s.youtube.com",
                                    "https://music.youtube.com",
                                ),
                            cpn = data.first,
                            expiredTime = now().plusSeconds(response.streamingData?.expiresInSeconds?.toLong() ?: 0L),
                            audioUrl = if (muxed) response.streamingData?.hlsManifestUrl else audioFormat?.url,
                            videoUrl = if (muxed) response.streamingData?.hlsManifestUrl else videoFormat?.url,
                            bpm = tidalBpm,
                            musicKey = tidalMusicKey,
                            keyScale = tidalKeyScale,
                        ),
                    ) { sessionVersion == youTube.sessionVersion }
                    // Media3 supplies the actual byte range, including seeks. Keep the URL we
                    // probed intact instead of imposing a second range (or a guessed file size).
                    if (sessionVersion != youTube.sessionVersion) {
                        emit(null)
                    } else {
                        emit(if (muxed) response.streamingData?.hlsManifestUrl else format?.url)
                    }
                }.onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    Logger.e("Stream", "$videoId: player resolution failed (${it::class.simpleName})")
                    emit(null)
                }
        }.flowOn(Dispatchers.IO)

    override fun initPlayback(
        playback: String,
        atr: String,
        watchTime: String,
        cpn: String,
        playlistId: String?,
    ): Flow<Pair<Int, Float>> =
        flow {
            youTube
                .initPlayback(playback, atr, watchTime, cpn, playlistId)
                .onSuccess { response ->
                    emit(response)
                }.onFailure {
                    Logger.e("InitPlayback", "Error: ${it::class.simpleName}")
                    emit(Pair(0, 0f))
                }
        }.flowOn(Dispatchers.IO)

    override fun updateWatchTimeFull(
        watchTime: String,
        cpn: String,
        playlistId: String?,
    ): Flow<Int> =
        flow {
            runCatching {
                youTube
                    .updateWatchTimeFull(watchTime, cpn, playlistId)
                    .onSuccess { response ->
                        emit(response)
                    }.onFailure {
                        it.printStackTrace()
                        emit(0)
                    }
            }
        }.flowOn(Dispatchers.IO)

    override fun updateWatchTime(
        playbackTrackingVideostatsWatchtimeUrl: String,
        watchTimeList: ArrayList<Float>,
        cpn: String,
        playlistId: String?,
    ): Flow<Int> =
        flow {
            runCatching {
                youTube
                    .updateWatchTime(
                        playbackTrackingVideostatsWatchtimeUrl,
                        watchTimeList,
                        cpn,
                        playlistId,
                    ).onSuccess { response ->
                        emit(response)
                    }.onFailure {
                        it.printStackTrace()
                        emit(0)
                    }
            }
        }.flowOn(Dispatchers.IO)

    override fun getSkipSegments(videoId: String): Flow<Resource<List<SponsorSkipSegments>>> =
        flow {
            youTube
                .getSkipSegments(videoId)
                .onSuccess { data ->
                    emit(Resource.Success(data.map { it.toSponsorSkipSegments() }))
                }.onFailure {
                    emit(Resource.Error(it.message ?: "Unknown error"))
                }
        }.flowOn(Dispatchers.IO)

    override fun getFullMetadata(videoId: String): Flow<Resource<Track>> =
        flow {
            Logger.w("getFullMetadata", "videoId: $videoId")
            youTube
                .getFullMetadata(videoId)
                .onSuccess {
                    emit(Resource.Success(it.toTrack()))
                }.onFailure {
                    Logger.e("getFullMetadata", "Error: ${it.message}")
                    emit(Resource.Error(it.message ?: "Unknown error"))
                }
        }.flowOn(Dispatchers.IO)

    override fun is403Url(url: String) = flow { emit(youTube.is403Url(url)) }.flowOn(Dispatchers.IO)

    override suspend fun invalidateFormat(videoId: String) {
        val version = youTube.sessionVersion
        recoveryLock.withLock {
            recoveryIds.add(videoId)
            if (recoveryIds.size > 64) recoveryIds.remove(recoveryIds.first())
        }
        withContext(Dispatchers.IO) {
            localDataSource.getNewFormat(videoId)?.let { format ->
                Logger.d("Stream", "Invalidating cached format for $videoId")
                localDataSource.updateNewFormat(
                    format,
                    format.copy(expiredTime = now().plusSeconds(-1)),
                ) { version == youTube.sessionVersion }
            }
        }
    }
}
