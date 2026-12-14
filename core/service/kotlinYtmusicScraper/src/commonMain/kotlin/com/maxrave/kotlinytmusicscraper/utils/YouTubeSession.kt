package com.maxrave.kotlinytmusicscraper.utils

import io.ktor.http.HeadersBuilder
import io.ktor.http.HttpHeaders
import java.security.MessageDigest
import kotlin.time.Clock
import kotlin.time.Instant

internal const val YT_MUSIC_ORIGIN = "https://music.youtube.com"

fun ByteArray.toHex(): String = joinToString(separator = "") { eachByte -> "%02x".format(eachByte) }

fun sha1(str: String): String = MessageDigest.getInstance("SHA-1").digest(str.toByteArray()).toHex()

fun parseCookieString(cookie: String): Map<String, String> =
    buildMap {
        for (part in cookie.split(';')) {
            val separator = part.indexOf('=')
            if (separator <= 0) continue
            val name = part.substring(0, separator).trim()
            if (name.isNotEmpty()) put(name, part.substring(separator + 1).trim())
        }
    }

/** Only used inside the first-party client guarded by ProtectYouTubeSession. */
internal fun HeadersBuilder.appendYouTubeSession(
    savedCookie: String?,
    authUser: Int,
    pageId: String?,
    customCookie: String? = null,
    now: Instant = Clock.System.now(),
) {
    // A session under validation must not inherit the saved account's channel or signing cookie.
    val cookie = (customCookie ?: savedCookie)?.takeIf { it.isNotBlank() } ?: return
    append(HttpHeaders.Cookie, cookie)
    append("X-Goog-Authuser", if (customCookie == null) authUser.toString() else "0")
    if (customCookie == null && !pageId.isNullOrBlank()) append("X-Goog-Pageid", pageId)

    val values = parseCookieString(cookie)
    val signingCookie =
        values["SAPISID"]?.takeIf { it.isNotBlank() }
            ?: values["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }
            ?: return
    val seconds = now.epochSeconds
    val signature = sha1("$seconds $signingCookie $YT_MUSIC_ORIGIN")
    append(HttpHeaders.Authorization, "SAPISIDHASH ${seconds}_$signature")
}
