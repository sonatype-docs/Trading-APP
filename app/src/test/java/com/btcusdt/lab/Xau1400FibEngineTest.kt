package com.btcusdt.lab

import com.btcusdt.lab.engine.Xau1400FibEngine
import com.btcusdt.lab.model.PackedMinuteArchive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.time.ZoneId

class Xau1400FibEngineTest {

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
    fun tpCancelsOppositeZoneForTheDay() {
        // 14:00 IST candle: Low=2000, High=2010 (range=10)
        // Top Short: +1.5 = 2015, SL +2.5 = 2025, TP +0.5 = 2005
        // Bottom Long: -0.5 = 1995, SL -1.5 = 1985, TP +0.5 = 2005
        val bars = listOf(
            // 14:00 IST anchor
            Triple(istMs(2025, 1, 10, 14, 0), 2002.0 to 2010.0, 2000.0 to 2008.0),
            // 14:01 IST taps Top Short at 2015
            Triple(istMs(2025, 1, 10, 14, 1), 2008.0 to 2016.0, 2008.0 to 2014.0),
            // 14:02 IST hits Short TP (low + 0.20 <= 2005 -> low <= 2004.80)
            Triple(istMs(2025, 1, 10, 14, 2), 2014.0 to 2014.0, 2004.0 to 2005.0),
            // 14:03 IST drops to 1990 (would tap Bottom Long -0.5 = 1995, MUST BE CANCELED!)
            Triple(istMs(2025, 1, 10, 14, 3), 2005.0 to 2005.0, 1990.0 to 1992.0)
        )
        val payload = Xau1400FibEngine.simulate(buildArchive(bars))
        assertEquals(1, payload.rawLegs.size)
        val leg = payload.rawLegs.first()
        assertEquals("TP", leg.exitComment)
        assertTrue(leg.size < 0.0)
        assertEquals(2015.0, leg.entryPrice, 0.01)
        assertEquals(2005.0, leg.exitPrice!!, 0.01)
    }

    @Test
    fun slLeavesOppositeZoneArmedForNextBar() {
        // 14:00 IST: Low=2000, High=2010 (range=10)
        // Top Short: Entry=2015, SL=2025, TP=2005
        // Bottom Long: Entry=1995 (+0.20 spread=1995.20), SL=1985, TP=2005
        val bars = listOf(
            Triple(istMs(2025, 1, 10, 14, 0), 2002.0 to 2010.0, 2000.0 to 2008.0),
            // 14:01 IST: taps Short (2015) and hits SL (2025) on same bar; also dips to 1994 (must NOT enter Long same bar!)
            Triple(istMs(2025, 1, 10, 14, 1), 2010.0 to 2026.0, 1994.0 to 2020.0),
            // 14:02 IST: taps Bottom Long (1995)
            Triple(istMs(2025, 1, 10, 14, 2), 2000.0 to 2000.0, 1994.0 to 1996.0),
            // 14:03 IST: hits Long TP (2005)
            Triple(istMs(2025, 1, 10, 14, 3), 1996.0 to 2006.0, 1996.0 to 2005.5)
        )
        val payload = Xau1400FibEngine.simulate(buildArchive(bars))
        assertEquals(2, payload.rawLegs.size)
        assertEquals("SL", payload.rawLegs[0].exitComment)
        assertTrue(payload.rawLegs[0].size < 0.0)
        assertEquals("TP", payload.rawLegs[1].exitComment)
        assertTrue(payload.rawLegs[1].size > 0.0)
        assertEquals(istMs(2025, 1, 10, 14, 2), payload.rawLegs[1].entryMs)
    }

    @Test
    fun sessionCloseAt1359ClosesOpenTrade() {
        val bars = listOf(
            Triple(istMs(2025, 1, 10, 14, 0), 2002.0 to 2010.0, 2000.0 to 2008.0),
            Triple(istMs(2025, 1, 10, 14, 1), 2008.0 to 2016.0, 2008.0 to 2014.0),
            Triple(istMs(2025, 1, 11, 13, 59), 2012.0 to 2013.0, 2010.0 to 2011.0)
        )
        val payload = Xau1400FibEngine.simulate(buildArchive(bars))
        assertEquals(1, payload.rawLegs.size)
        assertEquals("13:59 Session Close", payload.rawLegs[0].exitComment)
    }
}
