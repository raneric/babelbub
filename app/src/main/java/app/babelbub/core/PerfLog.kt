package app.babelbub.core

/**
 * Timings of the translate flow (OCR, cache, provider call, tokens), to tell our own overhead
 * apart from the provider's latency. Read them with `adb logcat -s Babelbub`.
 *
 * Only durations and counts are logged, never on-screen text: it is often private.
 * The sink is a no-op until [app.babelbub.BabelbubApp] points it at logcat, so JVM tests log nothing.
 */
object PerfLog {
    @Volatile
    var sink: (String) -> Unit = {}

    fun log(message: String) = sink(message)

    /** Runs [block] and returns its result with the time it took, in milliseconds. */
    inline fun <T> timed(block: () -> T): Pair<T, Long> {
        val start = System.nanoTime()
        val value = block()
        return value to (System.nanoTime() - start) / 1_000_000
    }
}
