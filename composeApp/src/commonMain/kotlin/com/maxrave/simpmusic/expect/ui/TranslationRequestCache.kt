package com.maxrave.simpmusic.expect.ui

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.TimeSource

/** Serializes model work, coalesces successful requests and bounds retained lyric text.
 * Failures and cancellations are never cached. A cancelled owner releases the lock so
 * a waiting caller can retry. No detached coroutine outlives the requesting screen.
 */
internal class TranslationRequestCache<K, V : Any>(
    private val maxEntries: Int = 8,
    private val maxWeight: Int = 160_000,
    private val weightOf: (K, V) -> Int,
) {
    private data class Entry<V>(val value: V, val weight: Int, val created: TimeSource.Monotonic.ValueTimeMark)
    private val mutex = Mutex()
    private val entries = linkedMapOf<K, Entry<V>>()
    private var weight = 0

    suspend fun getOrLoad(key: K, load: suspend () -> V): V = mutex.withLock {
        entries.remove(key)?.let { entry ->
            weight -= entry.weight
            if (entry.created.elapsedNow().inWholeMinutes < 30) {
                entries[key] = entry
                weight += entry.weight
                return@withLock entry.value
            }
        }
        val value = load()
        val entryWeight = weightOf(key, value).coerceAtLeast(1)
        if (entryWeight <= maxWeight && maxEntries > 0) {
            while (entries.isNotEmpty() && (entries.size >= maxEntries || weight + entryWeight > maxWeight)) {
                weight -= entries.remove(entries.keys.first())!!.weight
            }
            entries[key] = Entry(value, entryWeight, TimeSource.Monotonic.markNow())
            weight += entryWeight
        }
        value
    }
}

internal enum class TranslationFailure { TIMEOUT, MODEL, LANGUAGE, SAME_LANGUAGE, EMPTY }

internal class LyricsTranslationException(val reason: TranslationFailure, cause: Throwable? = null) :
    Exception(reason.name, cause)
