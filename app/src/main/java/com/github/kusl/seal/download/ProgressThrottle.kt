package com.github.kusl.seal.download

/**
 * Lets at most one update through every [intervalMillis]. yt-dlp can print dozens of progress
 * lines a second per download; pushing each one into UI state is what made the old app freeze.
 */
class ProgressThrottle(
    private val intervalMillis: Long,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private var last: Long? = null

    @Synchronized
    fun tryAcquire(): Boolean {
        val now = clock()
        val previous = last
        if (previous != null && now - previous < intervalMillis) return false
        last = now
        return true
    }
}

/** Keeps the last [capacity] lines of a task's output. Safe to call from yt-dlp's reader thread. */
class LogBuffer(private val capacity: Int) {
    private val lines = ArrayDeque<String>(capacity)

    @Synchronized
    fun add(line: String) {
        if (line.isBlank()) return
        if (lines.size == capacity) lines.removeFirst()
        lines.addLast(line)
    }

    @Synchronized
    fun addAll(text: String?) {
        text?.lineSequence()?.forEach(::add)
    }

    @Synchronized
    fun snapshot(): List<String> = lines.toList()
}
