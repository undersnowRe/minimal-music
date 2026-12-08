package com.maxrave.simpmusic.expect.ui

import com.maxrave.domain.data.model.metadata.Lyrics
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.maxrave.domain.utils.toSyncedLyrics
import kotlinx.coroutines.tasks.await

actual suspend fun translateLyricsWithGoogle(lyrics: Lyrics, targetLanguage: String): Lyrics? {
    val sourceLyrics = lyrics.toSyncedLyrics()
    val lines = sourceLyrics.lines.orEmpty()
    val sample = lines.asSequence().map { it.words }.filter { line -> line.any { it.isLetter() } }
        .take(12).joinToString(" ").take(500)
    if (sample.isBlank()) return null

    val target = TranslateLanguage.fromLanguageTag(targetLanguage.trim().replace('_', '-')) ?: return null
    val identifier = LanguageIdentification.getClient()
    val source = try {
        TranslateLanguage.fromLanguageTag(identifier.identifyLanguage(sample).await())
    } finally {
        identifier.close()
    } ?: return null
    if (source == target) return null

    val translator = Translation.getClient(
        TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build(),
    )
    return try {
        translator.downloadModelIfNeeded().await()
        val translations = mutableMapOf<String, String>()
        val translated = lines.map { line ->
            if (line.words.any { it.isLetter() }) {
                val text = translations[line.words] ?: translator.translate(line.words).await().also {
                    translations[line.words] = it
                }
                line.copy(words = text, syllables = null)
            } else {
                line
            }
        }
        sourceLyrics.copy(lines = translated, id = null, simpMusicLyrics = null)
    } finally {
        translator.close()
    }
}
