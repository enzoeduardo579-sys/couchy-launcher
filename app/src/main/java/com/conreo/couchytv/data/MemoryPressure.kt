package com.conreo.couchytv.data

import android.content.ComponentCallbacks2
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Critical memory pressure reported by the activity. The wallpaper player is
 * the one heavy object the launcher can give back, and it only does so here —
 * normal backgrounding keeps the decoder (and its last frame) alive.
 */
object MemoryPressure {

    var critical by mutableStateOf(false)
        private set

    fun onTrim(level: Int) {
        if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level == ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        ) {
            critical = true
        }
    }

    fun consume() {
        critical = false
    }
}
