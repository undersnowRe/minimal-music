package com.maxrave.kotlinytmusicscraper.extractor

import com.maxrave.kotlinytmusicscraper.models.response.PlayerResponse
import com.maxrave.kotlinytmusicscraper.models.response.PlayerResponse.StreamingData.Format
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackFormatsTest {
    private val json = Json {
        explicitNulls = false
        ignoreUnknownKeys = true
    }

    // Synthetic URLs only. These tests parse strings and never make requests.
    private val direct = "https://unit-test.googlevideo.com/fixture/direct"
    private val alternate = "https://unit-test.googlevideo.com/fixture/alternate"

    private fun response(
        fields: String,
        status: String = "OK",
    ) = json.decodeFromString<PlayerResponse>(
        """{"responseContext":{},"playabilityStatus":{"status":"$status","reason":"private detail"},$fields}""",
    )

    private fun formats(entries: String): List<Format> =
        assertNotNull(response(""""streamingData":{"adaptiveFormats":[$entries]}""").streamingData).adaptiveFormats

    @Test
    fun minimalResponseAllowsMissingMetadataAndExplicitNulls() {
        val player = response(
            """
            "videoDetails":{"videoId":"track","title":null},
            "playerConfig":{},
            "streamingData":{"formats":null,"adaptiveFormats":[
                {"itag":774,"mimeType":"audio/webm","url":"$direct","contentLength":"654321","audioQuality":null}
            ]},
            "playbackTracking":null
            """,
        )
        player.requirePlayable("track")
        val data = assertNotNull(player.streamingData)
        assertNull(data.formats)
        assertNull(assertNotNull(player.playerConfig).audioConfig)
        assertEquals(0, data.expiresInSeconds)
        val audio = data.adaptiveFormats.resolveUrls(emptyList(), null, false).single()
        assertEquals(774, audio.itag)
        assertEquals(654321L, audio.contentLength)
        assertEquals(0, audio.bitrate)
        assertTrue(audio.isAudio)
        assertEquals(direct, audio.url)
    }

    @Test
    fun absentAdaptiveFormatsAndVideoDetailsDoNotHideMuxedFormats() {
        val player = response(
            """
            "videoDetails":null,
            "streamingData":{"formats":[{"itag":18,"mimeType":"video/mp4","url":"$direct"}]}
            """,
        )
        player.requirePlayable("track")
        val data = assertNotNull(player.streamingData)
        assertTrue(data.adaptiveFormats.isEmpty())
        val video = data.formats.orEmpty().resolveUrls(emptyList(), null, false).single()
        assertFalse(video.isAudio)
        assertEquals(direct, video.url)
    }

    @Test
    fun mismatchedTrackIsRefusedEvenWithValidFormats() {
        val player = response(
            """
            "videoDetails":{"videoId":"other"},
            "streamingData":{"adaptiveFormats":[{"itag":141,"mimeType":"audio/mp4","url":"$direct"}]}
            """,
        )
        assertEquals("WRONG_TRACK", assertFailsWith<PlaybackUnavailable> { player.requirePlayable("track") }.status)
    }

    @Test
    fun refusalTakesPrecedenceAndOnlyReportsASafeStatusCode() {
        for (status in listOf("LOGIN_REQUIRED", "UNPLAYABLE", "ERROR", "unexpected detail", "A".repeat(49))) {
            val player = response(""""videoDetails":{"videoId":"other"}""", status)
            val error = assertFailsWith<PlaybackUnavailable> { player.requirePlayable("track") }
            val expected = if (status == "unexpected detail" || status.length > 48) "UNAVAILABLE" else status
            assertEquals(expected, error.status)
            assertEquals(expected, error.message)
        }
    }

    @Test
    fun mediaUrlsMustUseHttpsAndTheExactCdnDomainOrASubdomain() {
        assertTrue(direct.isMediaUrl())
        assertTrue("https://googlevideo.com:443/fixture".isMediaUrl())
        for (url in listOf(
            "",
            "http://unit-test.googlevideo.com/fixture",
            "https://notgooglevideo.com/fixture",
            "https://googlevideo.com.example.invalid/fixture",
            "https://unit-test.googlevideo.com:8443/fixture",
            "https://user@unit-test.googlevideo.com/fixture",
            "$direct with spaces",
            "$direct\\path",
        )) {
            assertFalse(url.isMediaUrl(), url)
        }
    }

    @Test
    fun retryReordersSameItagWithoutDuplicatingOrLosingDirectUrl() {
        val offered = formats("""{"itag":141,"mimeType":"audio/mp4","url":"$direct","contentLength":"100"}""")
        val extracted = listOf(141 to alternate, 774 to "$alternate?clen=999")
        val first = offered.resolveUrls(extracted, null, false)
        assertEquals(listOf(direct, alternate), first.map { it.url })
        assertEquals(listOf(141, 141), first.map { it.itag })
        assertEquals(100L, first.first().contentLength)
        assertNull(first.last().contentLength)
        assertEquals(first.reversed(), offered.resolveUrls(extracted, null, true))
        assertEquals(first.first(), offered.resolveUrls(listOf(141 to direct), null, true).single())
    }

    @Test
    fun onlyUsableMatchingUrlsAreKeptAndTheirOwnLengthsWin() {
        val offered = formats(
            """
            {"itag":140,"mimeType":"audio/mp4","url":null},
            {"itag":141,"mimeType":"audio/mp4","url":"https://example.invalid/fixture"},
            {"itag":251,"mimeType":"audio/webm","url":"$direct?clen=42","contentLength":"100"}
            """,
        )
        val extracted = listOf(140 to "https://example.invalid/fixture", 140 to "$alternate?clen=23")
        val result = offered.resolveUrls(extracted, null, false)
        assertEquals(listOf(140, 251), result.map { it.itag })
        assertEquals(listOf(23L, 42L), result.map { it.contentLength })
    }

    @Test
    fun languagePreferenceRanksDuplicateItagsBeforeUrlOrder() {
        val original = "$direct?xtags=acont%3Doriginal%3Alang%3Den"
        val dubbed = "$alternate?xtags=acont%3Ddubbed%3Alang%3Dja"
        val offered = formats("""{"itag":251,"mimeType":"audio/webm","url":"$original"}""")
        val extracted = listOf(251 to dubbed)
        assertEquals(dubbed, offered.resolveUrls(extracted, "JA-JP", false).first().url)
        assertEquals(original, offered.resolveUrls(extracted, "fr", true).first().url)
        assertEquals(original, offered.resolveUrls(extracted, null, true).first().url)
    }
}
