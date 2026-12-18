package com.btcusdt.lab

import com.btcusdt.lab.data.TradeAccounting
import com.btcusdt.lab.engine.SilverBulletEngine
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.PackedMinuteArchive
import com.btcusdt.lab.model.SilverAxis
import com.btcusdt.lab.model.SilverDates
import com.btcusdt.lab.model.SilverPreset
import com.btcusdt.lab.model.SilverTrendMatrix
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SilverBulletEngineTest {
    private val window = Instant.parse("2025-06-02T14:00:00Z").toEpochMilli()
    private val dates = SilverDates.parse("2025-06-01", "2025-06-08")

    private fun fixture(vararg trailing: IntArray): PackedMinuteArchive {
        val bars = List(5) { intArrayOf(101, 102, 100, 101) } + listOf(
            intArrayOf(100, 101, 99, 100), intArrayOf(102, 105, 102, 104), intArrayOf(105, 106, 104, 105)
        ) + trailing.toList()
        return PackedMinuteArchive(
            LongArray(bars.size) { window + (it - 5) * 60_000L },
            IntArray(bars.size) { bars[it][0] }, IntArray(bars.size) { bars[it][1] },
            IntArray(bars.size) { bars[it][2] }, IntArray(bars.size) { bars[it][3] }, priceScale = 1
        )
    }

    private fun preset(vararg overrides: Pair<SilverAxis, String>) = SilverPreset(
        MarketSymbol.NAS100, "2025-06-01", "2025-06-08", 1.0, 60.0, 0.0,
        SilverAxis.entries.associateWith { it.baseline } + mapOf(
            SilverAxis.REFERENCE to "5", SilverAxis.BODY to "0", SilverAxis.SETUP to "FVG"
        ) + overrides.toMap()
    )

    @Test
    fun signalFillsOnNextMinuteAndKeepsTradeWhenLaterSessionDataIsMissing() = runBlocking {
        val archive = fixture(intArrayOf(105, 119, 104, 110), intArrayOf(110, 118, 108, 117))
        val prepared = SilverBulletEngine.prepare(archive, dates, 1, 5)
        val result = SilverBulletEngine.evaluate(prepared, preset(), details = true)
        val leg = result.legs.single()
        assertEquals(window + 3 * 60_000, leg.entryMs)
        assertEquals(window + 4 * 60_000, leg.exitMs)
        assertEquals(105.0, leg.entryPrice, 0.0)
        assertEquals(117.0, leg.exitPrice!!, 0.0)
        assertEquals(120.0, result.result.all.net, 0.0)
        assertEquals(result.result.all.net, TradeAccounting.groupPositions(result.legs).first.single().brokerPnl, 0.0)
        assertTrue(result.result.incompleteWindows > 0)
    }

    @Test
    fun stopWinsAmbiguousMinuteAndBreakevenOnlyMovesAfterLaterBar() = runBlocking {
        val stopped = fixture(intArrayOf(105, 120, 98, 105))
        val loss = SilverBulletEngine.evaluate(SilverBulletEngine.prepare(stopped, dates, 1, 5),
            preset(SilverAxis.BE to "1"), details = true).legs.single()
        assertEquals("SL", loss.exitComment)
        assertEquals(loss.entryMs, loss.exitMs)

        val archive = fixture(intArrayOf(105, 114, 104, 110), intArrayOf(110, 112, 104, 108),
            intArrayOf(106, 108, 103, 105))
        val result = SilverBulletEngine.evaluate(SilverBulletEngine.prepare(archive, dates, 1, 5),
            preset(SilverAxis.BE to "1", SilverAxis.COMMISSION to "0.1"), details = true)
        val leg = result.legs.single()
        assertEquals("BE", leg.exitComment)
        assertEquals(window + 5 * 60_000, leg.exitMs)
        assertEquals(-2.1, result.result.all.net, 1e-9)
        assertEquals(0.0, result.result.all.reportedNet, 0.0)
        assertEquals(0, result.result.all.wins + result.result.all.losses)
    }
    @Test
    fun higherTimeframeTrendUsesClosedUtcCandlesAndSupportsEma() = runBlocking {
        val minute = 60_000L
        val start = Instant.parse("2025-05-31T00:00:00Z").toEpochMilli()
        val end = Instant.parse("2025-06-03T00:00:00Z").toEpochMilli()
        val count = ((end - start) / minute).toInt()
        val times = LongArray(count) { start + it * minute }
        val open = IntArray(count) { 100 }
        val close = IntArray(count) { 100 }

        fun prices(first: String, last: String, firstOpen: Int, lastClose: Int) {
            open[((Instant.parse(first).toEpochMilli() - start) / minute).toInt()] = firstOpen
            close[((Instant.parse(last).toEpochMilli() - start) / minute).toInt() - 1] = lastClose
        }

        prices("2025-05-31T00:00:00Z", "2025-06-01T00:00:00Z", 90, 95)
        prices("2025-06-01T00:00:00Z", "2025-06-02T00:00:00Z", 110, 100)
        prices("2025-06-02T08:00:00Z", "2025-06-02T12:00:00Z", 95, 110)
        prices("2025-06-02T12:00:00Z", "2025-06-02T16:00:00Z", 105, 85)
        prices("2025-06-02T13:00:00Z", "2025-06-02T14:00:00Z", 95, 105)
        prices("2025-06-02T00:00:00Z", "2025-06-03T00:00:00Z", 100, 130)
        val archive = PackedMinuteArchive(times, open,
            IntArray(count) { maxOf(open[it], close[it]) },
            IntArray(count) { minOf(open[it], close[it]) }, close, priceScale = 1)
        val trends = SilverBulletEngine.prepareTrends(archive, listOf("H1", "H4", "D1"), listOf(2))

        assertEquals(1, trends.direction("H1", window, "BODY", 2))
        assertEquals(1, trends.direction("H4", window, "BODY", 2))
        assertEquals(-1, trends.direction("D1", window, "BODY", 2))
        assertEquals(1, trends.direction("D1", window, "EMA", 2))
        assertEquals(-1, trends.direction("H4", window + 120 * minute, "BODY", 2))
        assertEquals(0, trends.direction("D1", start + 1440 * minute, "EMA", 2))
    }

    @Test
    fun matrixSkipsInactiveTrendAndEmaInputs() {
        val values = SilverAxis.entries.associateWith { listOf(it.baseline) } + mapOf(
            SilverAxis.BIAS to listOf("OFF", "H1", "H4", "D1"),
            SilverAxis.TREND_RULE to listOf("BODY", "EMA"),
            SilverAxis.TREND_LENGTH to listOf("20", "50")
        )
        val variants = SilverTrendMatrix.variants(values)
        assertEquals(10, variants.size)
        assertEquals(1, variants.count { it[SilverAxis.BIAS] == "OFF" })
        assertEquals(6, variants.count { it[SilverAxis.TREND_RULE] == "EMA" })
        assertEquals(20L, SilverTrendMatrix.count(2, values))
    }

}
