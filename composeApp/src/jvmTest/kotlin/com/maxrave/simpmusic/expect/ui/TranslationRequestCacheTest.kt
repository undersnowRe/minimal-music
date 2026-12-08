package com.maxrave.simpmusic.expect.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TranslationRequestCacheTest {
    private fun cache(entries: Int = 8, weight: Int = 100) =
        TranslationRequestCache<String, String>(entries, weight) { key, value -> key.length + value.length }

    @Test fun concurrentDuplicateRequestsLoadOnce() = runBlocking {
        val cache = cache()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val first = async { cache.getOrLoad("ja") { calls++; started.complete(Unit); release.await(); "日本語" } }
        started.await()
        val second = async { cache.getOrLoad("ja") { calls++; "wrong" } }
        yield()
        release.complete(Unit)
        assertEquals("日本語", first.await())
        assertEquals("日本語", second.await())
        assertEquals(1, calls)
    }

    @Test fun cancellationReleasesLockAndDoesNotCache() = runBlocking {
        val cache = cache()
        val started = CompletableDeferred<Unit>()
        val owner = launch { cache.getOrLoad("a") { started.complete(Unit); CompletableDeferred<String>().await() } }
        started.await()
        owner.cancelAndJoin()
        assertEquals("retry", cache.getOrLoad("a") { "retry" })
    }

    @Test fun failureCanBeRetried() = runBlocking {
        val cache = cache()
        assertFailsWith<IllegalStateException> { cache.getOrLoad("a") { error("offline") } }
        assertEquals("ok", cache.getOrLoad("a") { "ok" })
    }

    @Test fun leastRecentlyUsedEntryIsEvicted() = runBlocking {
        val cache = cache(entries = 2)
        cache.getOrLoad("a") { "A" }
        cache.getOrLoad("b") { "B" }
        assertEquals("A", cache.getOrLoad("a") { "wrong" })
        cache.getOrLoad("c") { "C" }
        assertEquals("new B", cache.getOrLoad("b") { "new B" })
    }

    @Test fun oversizeAnswerIsNotRetained() = runBlocking {
        val cache = cache(weight = 3)
        cache.getOrLoad("a") { "long" }
        assertEquals("new", cache.getOrLoad("a") { "new" })
    }

    @Test fun languageKeysStaySeparate() = runBlocking {
        val cache = cache()
        cache.getOrLoad("ja") { "日本語" }
        assertEquals("English", cache.getOrLoad("en") { "English" })
        assertEquals("日本語", cache.getOrLoad("ja") { "wrong" })
    }
}
