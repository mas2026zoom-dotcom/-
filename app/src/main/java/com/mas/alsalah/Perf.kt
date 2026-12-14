package com.mas.alsalah

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Measurement harness for the smoothness pass. It is completely inert unless
 * the app was launched with --ei perf 1, and it is stripped from the shipped
 * build before release. Nothing here changes what the app draws.
 */
internal object Perf {
    const val TAG = "PERF"

    @Volatile var enabled = false

    private val counts = ConcurrentHashMap<String, Int>()
    private val marks = ConcurrentHashMap<String, Long>()

    fun mark(name: String) {
        if (enabled) marks[name] = System.nanoTime()
    }

    fun span(label: String, nanos: Long) {
        if (enabled) Log.i(TAG, label + "=" + String.format(Locale.US, "%.1f", nanos / 1_000_000.0))
    }

    /** Milliseconds since the last [mark] of that name. */
    fun since(name: String, label: String) {
        if (!enabled) return
        val started = marks[name] ?: return
        span(label, System.nanoTime() - started)
    }

    fun count(name: String) {
        if (enabled) counts.merge(name, 1) { a, b -> a + b }
    }

    fun resetCounts() {
        counts.clear()
    }

    fun dump(where: String) {
        if (!enabled) return
        if (counts.isEmpty()) {
            Log.i(TAG, "recompose|" + where + "|(none)")
            return
        }
        counts.entries.sortedBy { it.key }.forEach { (name, value) ->
            Log.i(TAG, "recompose|" + where + "|" + name + "=" + value)
        }
    }
}

/** Counts how many times this screen's body composed, per dump window. */
@Composable
internal fun PerfRecompose(name: String) {
    if (Perf.enabled) SideEffect { Perf.count(name) }
}

/** Time from the last navigation mark to the first frame this screen drew. */
@Composable
internal fun PerfFirstFrame(name: String, mark: String = "nav") {
    if (!Perf.enabled) return
    LaunchedEffect(Unit) {
        withFrameNanos { }
        Perf.since(mark, "first_frame|" + name)
    }
}
