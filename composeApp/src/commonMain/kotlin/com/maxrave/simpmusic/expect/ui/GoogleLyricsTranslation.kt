package com.maxrave.simpmusic.expect.ui

import com.maxrave.domain.data.model.metadata.Lyrics

expect suspend fun translateLyricsWithGoogle(lyrics: Lyrics, targetLanguage: String): Lyrics?
