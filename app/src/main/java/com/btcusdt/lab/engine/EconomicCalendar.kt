package com.btcusdt.lab.engine

import com.btcusdt.lab.model.AccountedPosition
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

enum class MacroEventKind(val tag: String, val label: String) {
    FOMC("FOMC", "FOMC Rate Decision"),
    CPI("CPI", "US CPI Release"),
    NFP("NFP", "US Non-Farm Payrolls")
}

data class MacroEventMarker(
    val timestampMs: Long,
    val dateUtc: LocalDate,
    val kind: MacroEventKind,
    val impact: String = "HIGH"
)

data class NewsDayComparison(
    val newsTrades: Int,
    val newsNet: Double,
    val newsWinRate: Double,
    val newsPf: Double,
    val cleanTrades: Int,
    val cleanNet: Double,
    val cleanWinRate: Double,
    val cleanPf: Double
)

/**
 * Macro Economic Calendar markers (FOMC, US CPI, NFP) for 2021–2027
 * and strategy performance breakdown: News Days vs Clean Days.
 */
object EconomicCalendar {

    // Known FOMC 19:00 UTC / 18:00 UTC statement dates (2021–2026)
    private val FOMC_DATES = setOf(
        // 2021
        "2021-11-03", "2021-12-15",
        // 2022
        "2022-01-26", "2022-03-16", "2022-05-04", "2022-06-15", "2022-07-27", "2022-09-21", "2022-11-02", "2022-12-14",
        // 2023
        "2023-02-01", "2023-03-22", "2023-05-03", "2023-06-14", "2023-07-26", "2023-09-20", "2023-11-01", "2023-12-13",
        // 2024
        "2024-01-31", "2024-03-20", "2024-05-01", "2024-06-12", "2024-07-31", "2024-09-18", "2024-11-07", "2024-12-18",
        // 2025
        "2025-01-29", "2025-03-19", "2025-05-07", "2025-06-18", "2025-07-30", "2025-09-17", "2025-10-29", "2025-12-10",
        // 2026
        "2026-01-28", "2026-03-18", "2026-04-29", "2026-06-17", "2026-07-29", "2026-09-16", "2026-10-28", "2026-12-09"
    ).map { LocalDate.parse(it) }.toSet()

    val events: List<MacroEventMarker> by lazy {
        val list = mutableListOf<MacroEventMarker>()
        for (year in 2021..2026) {
            for (month in 1..12) {
                val first = LocalDate.of(year, month, 1)
                // NFP: First Friday of each month at 13:30 UTC (12:30 UTC DST)
                val nfp = first.with(TemporalAdjusters.firstInMonth(DayOfWeek.FRIDAY))
                list.add(
                    MacroEventMarker(
                        timestampMs = nfp.atTime(13, 30).toInstant(ZoneOffset.UTC).toEpochMilli(),
                        dateUtc = nfp,
                        kind = MacroEventKind.NFP
                    )
                )
                // US CPI: Typically 2nd Wednesday/Tuesday (around 12th–14th) at 13:30 UTC
                val cpi = LocalDate.of(year, month, 10).with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY))
                list.add(
                    MacroEventMarker(
                        timestampMs = cpi.atTime(13, 30).toInstant(ZoneOffset.UTC).toEpochMilli(),
                        dateUtc = cpi,
                        kind = MacroEventKind.CPI
                    )
                )
            }
        }
        for (d in FOMC_DATES) {
            list.add(
                MacroEventMarker(
                    timestampMs = d.atTime(19, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
                    dateUtc = d,
                    kind = MacroEventKind.FOMC
                )
            )
        }
        list.sortedBy { it.timestampMs }
    }

    private val newsDateSet: Set<LocalDate> by lazy {
        events.mapTo(HashSet()) { it.dateUtc }
    }

    fun eventsInRange(startMs: Long, endMs: Long): List<MacroEventMarker> {
        if (events.isEmpty()) return emptyList()
        val lo = lowerBound(startMs)
        val out = mutableListOf<MacroEventMarker>()
        for (i in lo until events.size) {
            val ev = events[i]
            if (ev.timestampMs > endMs) break
            out.add(ev)
        }
        return out
    }

    private fun lowerBound(targetMs: Long): Int {
        var lo = 0
        var hi = events.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (events[mid].timestampMs < targetMs) lo = mid + 1 else hi = mid
        }
        return lo
    }

    fun isNewsDay(ms: Long): Boolean =
        Instant.ofEpochMilli(ms).atOffset(ZoneOffset.UTC).toLocalDate() in newsDateSet

    fun compareNewsVsClean(positions: List<AccountedPosition>): NewsDayComparison {
        val newsList = mutableListOf<AccountedPosition>()
        val cleanList = mutableListOf<AccountedPosition>()
        for (p in positions) {
            val d = Instant.ofEpochMilli(p.entryMs).atOffset(ZoneOffset.UTC).toLocalDate()
            if (d in newsDateSet) newsList.add(p) else cleanList.add(p)
        }
        fun stats(list: List<AccountedPosition>): Triple<Double, Double, Double> {
            val net = list.sumOf { it.reportedPnl }
            val wins = list.count { it.isWin }
            val losses = list.count { it.isLoss }
            val wr = if (wins + losses > 0) (wins.toDouble() / (wins + losses)) * 100.0 else 0.0
            val gp = list.filter { it.reportedPnl > 0 }.sumOf { it.reportedPnl }
            val gl = list.filter { it.reportedPnl < 0 }.sumOf { -it.reportedPnl }
            val pf = if (gl > 0) gp / gl else if (gp > 0) 99.9 else 0.0
            return Triple(net, wr, pf)
        }
        val (nNet, nWr, nPf) = stats(newsList)
        val (cNet, cWr, cPf) = stats(cleanList)
        return NewsDayComparison(
            newsTrades = newsList.size,
            newsNet = nNet,
            newsWinRate = nWr,
            newsPf = nPf,
            cleanTrades = cleanList.size,
            cleanNet = cNet,
            cleanWinRate = cWr,
            cleanPf = cPf
        )
    }
}
