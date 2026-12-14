package com.maxrave.kotlinytmusicscraper.utils

import io.ktor.http.HeadersBuilder
import io.ktor.http.HttpHeaders
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class YouTubeSessionTest {
    private val instant = Instant.fromEpochMilliseconds(1_700_000_000_789L)
    private val expected = "SAPISIDHASH 1700000000_b20496a035e1d51c8350285583b2bada03fb56cf"

    private fun session(cookie: String?, custom: String? = null) =
        HeadersBuilder().apply {
            appendYouTubeSession(cookie, authUser = 2, pageId = "channel", customCookie = custom, now = instant)
        }.build()

    @Test
    fun signsInUnixSecondsWithEitherVariantAndPreservesPadding() {
        for (cookie in listOf("SAPISID=test-value==", "__Secure-3PAPISID=test-value==")) {
            val headers = session(cookie)
            assertEquals(expected, headers[HttpHeaders.Authorization])
            assertEquals(cookie, headers[HttpHeaders.Cookie])
            assertEquals("2", headers["X-Goog-Authuser"])
            assertEquals("channel", headers["X-Goog-Pageid"])
        }
    }

    @Test
    fun prefersNonblankPrimaryAndToleratesUnrelatedMalformedEntries() {
        assertEquals(expected, session("ignored;SAPISID=test-value==; __Secure-3PAPISID=other")[HttpHeaders.Authorization])
        assertEquals(expected, session("SAPISID=;__Secure-3PAPISID=test-value==;")[HttpHeaders.Authorization])
        assertNull(session("PREF=x; SAPISID=; __Secure-3PAPISID=")[HttpHeaders.Authorization])
    }

    @Test
    fun validationCannotMixExistingAndIncomingAccounts() {
        val custom = "SAPISID=test-value=="
        val headers = session("SAPISID=old", custom)
        assertEquals(expected, headers[HttpHeaders.Authorization])
        assertEquals(custom, headers[HttpHeaders.Cookie])
        assertEquals("0", headers["X-Goog-Authuser"])
        assertNull(headers["X-Goog-Pageid"])
        assertNull(session("SAPISID=old", "PREF=x")[HttpHeaders.Authorization])
    }

    @Test
    fun missingSessionNeverAddsAccountHeaders() {
        for (headers in listOf(session(null), session("   "), session("SAPISID=old", ""))) {
            assertNull(headers[HttpHeaders.Cookie])
            assertNull(headers[HttpHeaders.Authorization])
            assertNull(headers["X-Goog-Authuser"])
            assertNull(headers["X-Goog-Pageid"])
        }
    }
}
