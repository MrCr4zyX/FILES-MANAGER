package com.example.util

import java.util.Locale

/**
 * In-memory timing summary for the whole app, exported with the diagnostic log.
 * Stores only operation names, durations and item counts: no paths or file names.
 */
object PerfTrace {
    private class Stat {
        var runs = 0
        var totalMs = 0L
        var maxMs = 0L
        var slow = 0
        var maxItems = -1
    }

    private val stats = sortedMapOf<String, Stat>()

    /** Name of the screen on show, so slow frames can be told apart. */
    @Volatile var screen = "start"

    val hasData: Boolean get() = synchronized(stats) { stats.isNotEmpty() }

    fun now(): Long = System.nanoTime()

    /** Runs [block] and records its duration, also when it returns early or throws. */
    inline fun <T> measure(name: String, block: () -> T): T {
        val start = now()
        try {
            return block()
        } finally {
            record(name, start)
        }
    }

    fun record(name: String, startNanos: Long, items: Int = -1) {
        if (MediaDeleteDiagnostics.enabled) add(name, (now() - startNanos) / 1_000_000L, items)
    }

    /** Adds a sample even while recording is off (used once, for app start). */
    fun add(name: String, ms: Long, items: Int = -1, slowMs: Long = 500L) = synchronized(stats) {
        val stat = stats.getOrPut(name) { Stat() }
        stat.runs++
        stat.totalMs += ms
        stat.maxMs = maxOf(stat.maxMs, ms)
        if (ms > slowMs) stat.slow++
        stat.maxItems = maxOf(stat.maxItems, items)
    }

    fun report(): String = synchronized(stats) {
        buildString {
            append("\nPERFORMANCE (since app start)\n")
            append("name | runs | avg ms | max ms | slow | max items\n")
            stats.forEach { (name, s) ->
                append(String.format(Locale.US, "%s | %d | %d | %d | %d | %s\n",
                    name, s.runs, s.totalMs / s.runs, s.maxMs, s.slow,
                    if (s.maxItems < 0) "-" else s.maxItems.toString()))
            }
            append("slow = over 500 ms; for ui_frame_* = over 32 ms.\n")
        }
    }

    fun clear() = synchronized(stats) { stats.clear() }
}
