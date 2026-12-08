package com.maxrave.simpmusic.expect.ui

import com.maxrave.domain.data.model.metadata.Lyrics
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.maxrave.domain.utils.toSyncedLyrics
import java.util.Locale
import androidx.appcompat.app.AppCompatDelegate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

private data class TranslationKey(val lyrics: Lyrics, val language: String)
private val translationCache = TranslationRequestCache<TranslationKey, Lyrics>(weightOf = { key, value ->
    key.lyrics.lines.orEmpty().sumOf { it.words.length + 64 } + value.lines.orEmpty().sumOf { it.words.length + 64 }
})

actual suspend fun translateLyricsWithGoogle(lyrics: Lyrics, targetLanguage: String): Lyrics? {
    // A blank setting follows the app language, falling back to the device locale.
    val tag = targetLanguage.trim().replace('_', '-').ifBlank {
        AppCompatDelegate.getApplicationLocales()[0]?.toLanguageTag() ?: Locale.getDefault().toLanguageTag()
    }
    val target = TranslateLanguage.fromLanguageTag(tag)
        ?: throw LyricsTranslationException(TranslationFailure.LANGUAGE)
    val synced = lyrics.toSyncedLyrics()
    val sourceLyrics = synced.copy(
        id = null,
        simpMusicLyrics = null,
        lines = synced.lines?.map { it.copy(syllables = null) },
    )
    return translationCache.getOrLoad(TranslationKey(sourceLyrics, target)) {
        val lines = sourceLyrics.lines.orEmpty()
        val sample = lines.asSequence().map { it.words }.filter { line -> line.any { it.isLetter() } }
            .take(24).joinToString(" ").take(1000)
        if (sample.isBlank()) throw LyricsTranslationException(TranslationFailure.EMPTY)

        val identifier = LanguageIdentification.getClient()
        val detected = try {
            withTimeoutOrNull(10_000L) { identifier.identifyLanguage(sample).await() }
                ?: throw LyricsTranslationException(TranslationFailure.TIMEOUT)
        } finally {
            identifier.close()
        }
        val source = TranslateLanguage.fromLanguageTag(detected)
            ?: throw LyricsTranslationException(TranslationFailure.LANGUAGE)
        if (source == target) throw LyricsTranslationException(TranslationFailure.SAME_LANGUAGE)

        val translator = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build(),
        )
        try {
            // Download is normally a local availability check after the first use. Do not
            // retry blindly: the SDK manages downloads and the user can retry after reconnecting.
            try {
                withTimeoutOrNull(90_000L) { translator.downloadModelIfNeeded().await(); true }
                    ?: throw LyricsTranslationException(TranslationFailure.TIMEOUT)
            } catch (error: CancellationException) {
                throw error
            } catch (error: LyricsTranslationException) {
                throw error
            } catch (error: Exception) {
                throw LyricsTranslationException(TranslationFailure.MODEL, error)
            }
            withTimeoutOrNull(60_000L) {
                val translations = mutableMapOf<String, String>()
                val translated = lines.map { line ->
                    if (line.words.any { it.isLetter() }) {
                        val text = translations[line.words] ?: translator.translate(line.words).await().also {
                            if (it.isBlank()) throw LyricsTranslationException(TranslationFailure.EMPTY)
                            translations[line.words] = it
                        }
                        line.copy(words = text, syllables = null)
                    } else {
                        line
                    }
                }
                sourceLyrics.copy(lines = translated)
            } ?: throw LyricsTranslationException(TranslationFailure.TIMEOUT)
        } finally {
            translator.close()
        }
    }
}
