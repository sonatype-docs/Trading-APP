package com.btcusdt.lab

import com.btcusdt.lab.engine.IstGoldFibSbmEngine
import com.btcusdt.lab.model.PackedMinuteArchive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class IstGoldFibSbmEngineTest {

    private val ist = ZoneId.of("Asia/Kolkata")

    private fun istMs(year: Int, month: Int, day: Int, hour: Int, min: Int): Long =
        ZonedDateTime.of(year, month, day, hour, min, 0, 0, ist).toInstant().toEpochMilli()

    private fun buildArchive(bars: List<Triple<Long, Pair<Double, Double>, Pair<Double, Double>>>): PackedMinuteArchive {
        val n = bars.size
        val ms = LongArray(n)
        val o = IntArray(n)
        val h = IntArray(n)
        val l = IntArray(n)
        val c = IntArray(n)
        for (i in 0 until n) {
            ms[i] = bars[i].first
            o[i] = (bars[i].second.first * 100.0).toInt()
            h[i] = (bars[i].second.second * 100.0).toInt()
            l[i] = (bars[i].third.first * 100.0).toInt()
            c[i] = (bars[i].third.second * 100.0).toInt()
        }
        return PackedMinuteArchive(ms, o, h, l, c)
    }

    @Test
    fun mode2pmEntersOnCloseAndTakes3RTarget() {
        // 14:00 IST candle: Low=2000, High=2010 -> range=10
        // Upper entry (+1.5)=2015, Upper stop (+2.5)=2025
        // 14:01 taps 2015 and closes at 2016 -> risk=2025-2016=9, target=2016 - 27 = 1989
        val bars = listOf(
            Triple(istMs(2025, 1, 10, 14, 0), 2002.0 to 2010.0, 2000.0 to 2008.0),
            Triple(istMs(2025, 1, 10, 14, 1), 2008.0 to 2016.5, 2008.0 to 2016.0),
            Triple(istMs(2025, 1, 10, 14, 2), 2016.0 to 2016.0, 1988.0 to 1990.0),
            Triple(istMs(2025, 1, 10, 14, 3), 1990.0 to 1992.0, 1980.0 to 1985.0)
        )
        val payload = IstGoldFibSbmEngine.simulate(buildArchive(bars))
        assertEquals(1, payload.rawLegs.size)
        val leg = payload.rawLegs.first()
        assertEquals("TP", leg.exitComment)
        assertTrue(leg.size < 0.0)
        assertEquals(2016.0, leg.entryPrice, 0.01)
        assertEquals(1989.0, leg.exitPrice!!, 0.01)
        assertTrue((leg.brokerPnl ?: 0.0) > 0.0)
    }

    @Test
    fun modeSbmClubsThreeCandlesAndTriggers5pm() {
        val sbmPine = """
            string strategyModeInput = input.string("SBM (5 PM & 7 PM)", "Strategy Mode")
        """.trimIndent()
        // 16:56-16:58 clubbed range: Low=2000, High=2010 -> range=10
        // Lower entry (-0.5)=1995, Lower stop (-1.5)=1985
        // 17:00 taps 1995 and closes at 1996 -> risk=11, target=1996 + 33 = 2029
        val bars = listOf(
            Triple(istMs(2025, 1, 10, 16, 56), 2003.0 to 2006.0, 2001.0 to 2005.0),
            Triple(istMs(2025, 1, 10, 16, 57), 2005.0 to 2010.0, 2004.0 to 2008.0),
            Triple(istMs(2025, 1, 10, 16, 58), 2008.0 to 2009.0, 2000.0 to 2002.0),
            Triple(istMs(2025, 1, 10, 17, 0), 2002.0 to 2002.0, 1994.0 to 1996.0),
            Triple(istMs(2025, 1, 10, 17, 1), 1996.0 to 2030.0, 1996.0 to 2029.5)
        )
        val payload = IstGoldFibSbmEngine.simulate(buildArchive(bars), pineCode = sbmPine)
        assertEquals(1, payload.rawLegs.size)
        val leg = payload.rawLegs.first()
        assertEquals("TP", leg.exitComment)
        assertTrue(leg.size > 0.0)
        assertEquals(1996.0, leg.entryPrice, 0.01)
        assertEquals(2029.0, leg.exitPrice!!, 0.01)
    }
}
