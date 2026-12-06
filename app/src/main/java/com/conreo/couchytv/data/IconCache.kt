package com.conreo.couchytv.data

import android.graphics.Bitmap
import android.util.LruCache

/**
 * Bounded in-memory bitmap cache shared by every scan and re-scan.
 *
 * The disk cache in [AppRepository] avoids re-decoding across process starts;
 * this one avoids re-decoding across activity restarts and rescans inside one
 * process. The 24 MB ceiling is what keeps the whole launcher (icons + banners
 * + one video decoder) inside the RAM budget of a 2 GB TV: an unbounded map of
 * 1080p banners is ~10x that.
 */
object IconCache {

    private const val MAX_BYTES = 24 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun get(key: String): Bitmap? = runCatching { cache.get(key) }.getOrNull()

    fun put(key: String, bitmap: Bitmap) {
        runCatching { cache.put(key, bitmap) }
    }

    /** Drops every bitmap. Callers keep their own references until they rescan. */
    fun clear() {
        runCatching { cache.evictAll() }
    }
}
