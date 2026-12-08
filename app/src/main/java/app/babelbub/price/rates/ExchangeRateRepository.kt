package app.babelbub.price.rates

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where the last downloaded rates are kept between app launches. */
interface RateStore {
    suspend fun load(): RateTable?
    suspend fun save(table: RateTable)
}

/**
 * The exchange rates used to convert prices. A tap never waits for the network: it uses the
 * last saved rates, and [refreshIfStale] downloads new ones in the background at most every
 * [maxAgeMillis]. Offline, the last saved rates keep working, however old.
 *
 * Unlike translations, rates are kept on disk: they say nothing about what was on screen.
 *
 * @param sources tried in order until one answers
 */
class ExchangeRateRepository(
    private val store: RateStore,
    private val sources: List<RateSource>,
    private val now: () -> Long = System::currentTimeMillis,
    private val maxAgeMillis: Long = MAX_AGE_MILLIS,
    private val retryAfterMillis: Long = RETRY_AFTER_MILLIS,
) {
    private val mutex = Mutex()

    @Volatile
    private var memory: RateTable? = null

    @Volatile
    private var loaded = false

    /** No source answered at this time; don't ask again before [retryAfterMillis]. */
    @Volatile
    private var lastFailureAt: Long? = null

    /** The rates to use now, possibly old; null if none were ever downloaded. */
    suspend fun current(): RateTable? {
        if (!loaded) {
            memory = memory ?: runCatching { store.load() }.getOrNull()
            loaded = true
        }
        return memory
    }

    /**
     * Downloads new rates if the saved ones are older than [maxAgeMillis] (or missing).
     * Never throws: on failure the saved rates stay. Returns the rates to use.
     */
    suspend fun refreshIfStale(): RateTable? = mutex.withLock {
        val saved = current()
        val time = now()
        if (saved != null && time - saved.fetchedAtMillis < maxAgeMillis) return saved
        lastFailureAt?.let { if (time - it < retryAfterMillis) return saved }
        for (source in sources) {
            try {
                val table = source.fetch(time)
                memory = table
                lastFailureAt = null
                runCatching { store.save(table) }
                return table
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Try the next source.
            }
        }
        lastFailureAt = time
        saved
    }

    companion object {
        /** The sources update daily; twice a day keeps them fresh without wasting data. */
        const val MAX_AGE_MILLIS = 12 * 60 * 60 * 1000L

        /** After every source failed (offline, most likely), wait this long before trying again. */
        const val RETRY_AFTER_MILLIS = 10 * 60 * 1000L
    }
}
