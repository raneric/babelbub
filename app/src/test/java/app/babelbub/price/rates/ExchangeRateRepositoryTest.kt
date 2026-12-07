package app.babelbub.price.rates

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.IOException

class ExchangeRateRepositoryTest {

    private class MemoryStore(var table: RateTable? = null) : RateStore {
        var saves = 0
        override suspend fun load() = table
        override suspend fun save(table: RateTable) {
            this.table = table
            saves++
        }
    }

    private class FakeSource(name: String, var fail: Boolean = false) : RateSource(name, emptyList()) {
        var calls = 0
        override fun parse(body: String, fetchedAtMillis: Long) = error("unused")
        override suspend fun fetch(now: Long): RateTable {
            calls++
            if (fail) throw IOException("offline")
            return RateTable("CNY", mapOf("MGA" to 600.0), now, name)
        }
    }

    private var clock = 1_000_000L
    private val hour = 60 * 60 * 1000L

    private fun repo(store: RateStore, vararg sources: RateSource) =
        ExchangeRateRepository(store, sources.toList(), now = { clock })

    @Test
    fun downloadsWhenNothingIsSaved() = runTest {
        val store = MemoryStore()
        val repo = repo(store, FakeSource("a"))
        assertNull(repo.current())
        val t = repo.refreshIfStale()!!
        assertEquals("a", t.source)
        assertSame(t, repo.current())
        assertEquals(1, store.saves)
    }

    @Test
    fun freshRatesAreNotDownloadedAgain() = runTest {
        val source = FakeSource("a")
        val store = MemoryStore(RateTable("CNY", mapOf("MGA" to 1.0), clock - hour, "old"))
        repo(store, source).refreshIfStale()
        assertEquals(0, source.calls)
    }

    @Test
    fun staleRatesAreReplaced() = runTest {
        val store = MemoryStore(RateTable("CNY", mapOf("MGA" to 1.0), clock - 13 * hour, "old"))
        assertEquals("a", repo(store, FakeSource("a")).refreshIfStale()!!.source)
    }

    @Test
    fun fallsBackToTheNextSource() = runTest {
        val first = FakeSource("a", fail = true)
        assertEquals("b", repo(MemoryStore(), first, FakeSource("b")).refreshIfStale()!!.source)
        assertEquals(1, first.calls)
    }

    @Test
    fun offlineKeepsTheOldRatesAndWaitsBeforeRetrying() = runTest {
        val old = RateTable("CNY", mapOf("MGA" to 1.0), clock - 40 * hour, "old")
        val source = FakeSource("a", fail = true)
        val repo = repo(MemoryStore(old), source)
        assertEquals(old, repo.refreshIfStale())
        clock += 60_000
        assertEquals(old, repo.refreshIfStale())
        assertEquals(1, source.calls)
        clock += ExchangeRateRepository.RETRY_AFTER_MILLIS
        source.fail = false
        assertEquals("a", repo.refreshIfStale()!!.source)
    }
}
