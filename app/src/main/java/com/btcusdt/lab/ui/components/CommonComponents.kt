package com.btcusdt.lab.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.model.EquityPoint
import com.btcusdt.lab.model.Mt5AutoStatus
import com.btcusdt.lab.model.PeakEndSummary
import com.btcusdt.lab.ui.theme.LabSpacing
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

private val usFmt: NumberFormat = NumberFormat.getNumberInstance(Locale.US).apply {
    minimumFractionDigits = 2
    maximumFractionDigits = 2
}

private val intFmt: NumberFormat = NumberFormat.getIntegerInstance(Locale.US)

fun fmtUsd(value: Double, signed: Boolean = true): String {
    val absStr = usFmt.format(abs(value))
    return when {
        value < -0.005 -> "-$$absStr"
        signed && value > 0.005 -> "+$$absStr"
        else -> "$$absStr"
    }
}

fun fmtPrice(value: Double): String = usFmt.format(value)

fun fmtInt(value: Int): String = intFmt.format(value)

fun fmtPct(value: Double, decimals: Int = 2): String = "%.${decimals}f%%".format(Locale.US, value)

fun fmtRatio(value: Double): String = "%.2f".format(Locale.US, value)

/** Keep chart drawing bounded while retaining the high/low shape of each interval. */
private fun downsampleEquityPoints(points: List<EquityPoint>, maxPoints: Int = 600): List<EquityPoint> {
    if (points.size <= maxPoints) return points
    val target = maxPoints.coerceAtLeast(16)
    val interior = (target - 2).coerceAtLeast(1)
    val bucketSize = (points.size - 2).toDouble() / interior
    val sampled = ArrayList<EquityPoint>(target + 2)
    sampled += points.first()
    for (bucket in 0 until interior) {
        val start = 1 + (bucket * bucketSize).toInt()
        val endExclusive = (1 + ((bucket + 1) * bucketSize).toInt()).coerceAtMost(points.size - 1)
        if (start >= endExclusive) continue
        val window = points.subList(start, endExclusive)
        // Preserve excursions rather than simply dropping peaks and troughs.
        sampled += window.minBy { it.reportedEquity }
        sampled += window.maxBy { it.reportedEquity }
    }
    sampled += points.last()
    return sampled.distinctBy { it.timeMs }.sortedBy { it.timeMs }
}

@Composable
fun KpiCard(
    title: String,
    value: String,
    subtitle: String? = null,
    valueColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    val shadowTint = if (lab.isDark) lab.accentCyan.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    Card(
        modifier = modifier.shadow(4.dp, RoundedCornerShape(16.dp), ambientColor = shadowTint, spotColor = shadowTint),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, lab.cardBorderSubtle)
    ) {
        Column(modifier = Modifier.padding(horizontal = LabSpacing.md, vertical = LabSpacing.md)) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = lab.textLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(LabSpacing.xs))
            Text(
                text = value,
                fontFamily = MonoFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = valueColor ?: lab.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(LabSpacing.xs))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = lab.textBody,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun DisclaimerBanner(
    text: String,
    accent: Color? = null,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    val tint = accent ?: lab.warningAmber
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = if (lab.isDark) 0.08f else 0.06f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.18f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = LabSpacing.md, vertical = LabSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = "Method note",
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(LabSpacing.sm))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = lab.textBody
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val lab = LocalLabColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = LabSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LabSpacing.xs)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = lab.textLabel)
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SelectablePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accentColor: Color? = null,
    tag: String = "",
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    val haptics = LocalHapticFeedback.current
    val accent = accentColor ?: lab.accentCyan
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else lab.panelElevated,
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.45f) else lab.cardBorderSubtle),
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = LabSpacing.md, vertical = LabSpacing.sm),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontFamily = MonoFont,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 11.sp,
                color = if (selected) accent else lab.textBody,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MetricKeyValueRow(
    label: String,
    value: String,
    valueColor: Color? = null
) {
    val lab = LocalLabColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = LabSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = lab.textLabel,
            modifier = Modifier.weight(0.45f)
        )
        Spacer(Modifier.width(LabSpacing.md))
        Text(
            text = value,
            fontFamily = MonoFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = valueColor ?: lab.textPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
fun EquityDrawdownChart(
    points: List<EquityPoint>,
    showBrokerOverlay: Boolean = true,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(190.dp)
) {
    val lab = LocalLabColors.current
    val renderPoints = remember(points) { downsampleEquityPoints(points) }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, lab.subtleBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Equity & Drawdown Curve", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LegendDot("Reported", lab.bullish)
                    if (showBrokerOverlay) LegendDot("Broker", lab.accentCyan)
                    LegendDot("DD", lab.bearish)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (renderPoints.size < 2) {
                LabEmptyState(
                    icon = Icons.Outlined.Info,
                    title = "No curve data for current filter",
                    guidance = "Adjust zone toggles or date range to plot equity and drawdown."
                )
            } else {
                Canvas(modifier = modifier) {
                    val w = size.width
                    val h = size.height
                    val eqHeight = h * 0.72f
                    val ddTop = h * 0.78f
                    val ddHeight = h * 0.20f

                    var minEq = 0.0
                    var maxEq = 0.0
                    var maxDd = 1.0
                    for (p in renderPoints) {
                        if (p.reportedEquity < minEq) minEq = p.reportedEquity
                        if (p.reportedEquity > maxEq) maxEq = p.reportedEquity
                        if (p.brokerEquity < minEq) minEq = p.brokerEquity
                        if (p.brokerEquity > maxEq) maxEq = p.brokerEquity
                        if (p.drawdown > maxDd) maxDd = p.drawdown
                    }
                    val span = (maxEq - minEq).coerceAtLeast(100.0)
                    fun xFor(i: Int) = (i.toFloat() / (renderPoints.size - 1)) * w
                    fun yEq(v: Double) = eqHeight - (((v - minEq) / span).toFloat() * (eqHeight - 8f)) - 4f

                    // Subtle grid lines
                    for (g in 0..3) {
                        val gy = (eqHeight / 3f) * g
                        drawLine(lab.gridLine, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                    }
                    // Zero line
                    val zeroY = yEq(0.0)
                    drawLine(lab.axisText.copy(alpha = 0.4f), Offset(0f, zeroY), Offset(w, zeroY), strokeWidth = 1.2f)

                    // Reported equity path + area fill
                    val eqPath = Path()
                    val fillPath = Path()
                    renderPoints.forEachIndexed { idx, p ->
                        val x = xFor(idx)
                        val y = yEq(p.reportedEquity)
                        if (idx == 0) {
                            eqPath.moveTo(x, y)
                            fillPath.moveTo(x, eqHeight)
                            fillPath.lineTo(x, y)
                        } else {
                            eqPath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, eqHeight)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lab.bullish.copy(alpha = 0.24f), Color.Transparent),
                            startY = 0f,
                            endY = eqHeight
                        )
                    )
                    drawPath(eqPath, color = lab.bullish, style = Stroke(width = 2.4f, cap = StrokeCap.Round))

                    // Broker net overlay
                    if (showBrokerOverlay) {
                        val brPath = Path()
                        renderPoints.forEachIndexed { idx, p ->
                            val x = xFor(idx)
                            val y = yEq(p.brokerEquity)
                            if (idx == 0) brPath.moveTo(x, y) else brPath.lineTo(x, y)
                        }
                        drawPath(brPath, color = lab.accentCyan.copy(alpha = 0.8f), style = Stroke(width = 1.5f))
                    }

                    // Drawdown area below
                    val ddPath = Path()
                    ddPath.moveTo(0f, ddTop)
                    renderPoints.forEachIndexed { idx, p ->
                        val x = xFor(idx)
                        val y = ddTop + ((p.drawdown / maxDd).toFloat().coerceIn(0f, 1f) * ddHeight)
                        ddPath.lineTo(x, y)
                    }
                    ddPath.lineTo(w, ddTop)
                    ddPath.close()
                    drawPath(ddPath, color = lab.bearish.copy(alpha = 0.35f))
                }
            }
        }
    }
}

@Composable
fun DualEquityChart(
    title: String,
    primaryLabel: String,
    primaryPoints: List<EquityPoint>,
    secondaryLabel: String,
    secondaryPoints: List<EquityPoint>,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(160.dp)
) {
    val lab = LocalLabColors.current
    val renderPrimary = remember(primaryPoints) { downsampleEquityPoints(primaryPoints) }
    val renderSecondary = remember(secondaryPoints) { downsampleEquityPoints(secondaryPoints) }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, lab.subtleBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LegendDot(primaryLabel, lab.bullish)
                    LegendDot(secondaryLabel, lab.accentCyan)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (renderPrimary.size < 2 && renderSecondary.size < 2) {
                Box(modifier, contentAlignment = Alignment.Center) {
                    Text("Run simulation to view comparison curves", style = MaterialTheme.typography.bodySmall, color = lab.textMuted)
                }
            } else {
                Canvas(modifier = modifier) {
                    val w = size.width
                    val h = size.height
                    val allVals = renderPrimary.map { it.reportedEquity } + renderSecondary.map { it.reportedEquity }
                    val minV = (allVals.minOrNull() ?: 0.0).coerceAtMost(0.0)
                    val maxV = (allVals.maxOrNull() ?: 100.0).coerceAtLeast(100.0)
                    val span = (maxV - minV).coerceAtLeast(100.0)

                    fun drawCurve(pts: List<EquityPoint>, color: Color, strokeWidth: Float) {
                        if (pts.size < 2) return
                        val path = Path()
                        pts.forEachIndexed { idx, p ->
                            val x = (idx.toFloat() / (pts.size - 1)) * w
                            val y = h - (((p.reportedEquity - minV) / span).toFloat() * (h - 12f)) - 6f
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
                    }

                    val zeroY = h - (((0.0 - minV) / span).toFloat() * (h - 12f)) - 6f
                    drawLine(lab.gridLine, Offset(0f, zeroY), Offset(w, zeroY), strokeWidth = 1.2f)
                    drawCurve(renderSecondary, lab.accentCyan, 1.8f)
                    drawCurve(renderPrimary, lab.bullish, 2.5f)
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    val lab = LocalLabColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(color, RoundedCornerShape(50))
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
    }
}

private data class NoTradeWindowInfo(
    val title: String,
    val endsAtMs: Long,
    val partialActive: Boolean = false
)

private fun resolveActiveNoTradeWindow(
    nowMs: Long,
    autoStatus: Mt5AutoStatus?,
    perfExcludedHours: Set<Int>,
    perfExcludedWeekdays: Set<String>,
    excludeWeekends: Boolean
): NoTradeWindowInfo? {
    val ist = ZoneId.of("Asia/Kolkata")
    val enabledRunners = autoStatus?.runners?.filter { it.enabled }.orEmpty()
    if (enabledRunners.isEmpty()) return null
    val zdt = Instant.ofEpochMilli(nowMs).atZone(ist)
    fun dayShort(dow: DayOfWeek): String = when (dow) {
        DayOfWeek.MONDAY -> "mon"
        DayOfWeek.TUESDAY -> "tue"
        DayOfWeek.WEDNESDAY -> "wed"
        DayOfWeek.THURSDAY -> "thu"
        DayOfWeek.FRIDAY -> "fri"
        DayOfWeek.SATURDAY -> "sat"
        DayOfWeek.SUNDAY -> "sun"
    }
    val curDay = dayShort(zdt.dayOfWeek)
    val curH = zdt.hour
    val todayIstStr = zdt.toLocalDate().toString()
    if (autoStatus?.pauseUntilIstDate == todayIstStr) {
        val nextMidnightMs = zdt.toLocalDate().plusDays(1).atStartOfDay(ist).toInstant().toEpochMilli()
        val nextRunner = enabledRunners.firstOrNull { r ->
            val dEx = r.excludedWeekdays.map { it.take(3).lowercase() }.toSet()
            dayShort(zdt.toLocalDate().plusDays(1).dayOfWeek) !in dEx && (0 !in r.excludedHours)
        }
        val resumeTxt = if (nextRunner != null) "LIQ60 resets 00:00 IST in" else "Resumes tomorrow in"
        return NoTradeWindowInfo(
            title = "⏸ DONE FOR TODAY ($todayIstStr) • $resumeTxt",
            endsAtMs = nextMidnightMs,
            partialActive = false
        )
    }

    fun runnerActiveNow(r: com.btcusdt.lab.model.Mt5AutoRunner): Boolean {
        val dEx = r.excludedWeekdays.map { it.take(3).lowercase() }.toSet()
        return (curDay !in dEx) && (curH !in r.excludedHours)
    }

    // Intersection: only show full NO-TRADE banner when EVERY enabled runner is blocked
    val exclHours = enabledRunners.map { it.excludedHours.toSet() }.reduce { a, b -> a intersect b }
    val exclDays = enabledRunners.map { r -> r.excludedWeekdays.map { it.take(3).lowercase() }.toSet() }.reduce { a, b -> a intersect b }

    val activeNow = enabledRunners.filter { runnerActiveNow(it) }
    val pausedNow = enabledRunners.filter { !runnerActiveNow(it) }
    if (activeNow.isNotEmpty() && pausedNow.isNotEmpty()) {
        val p = pausedNow.first()
        val pExclH = p.excludedHours.toSet()
        val pExclD = p.excludedWeekdays.map { it.take(3).lowercase() }.toSet()
        var nextZdt = zdt.withMinute(0).withSecond(0).withNano(0)
        var step = 0
        while (step < 168) {
            nextZdt = nextZdt.plusHours(1)
            step++
            if (dayShort(nextZdt.dayOfWeek) !in pExclD && nextZdt.hour !in pExclH) break
        }
        val aLabel = activeNow.joinToString("+") { r ->
            when {
                r.strategyType == "LIQ_SWEEP" || r.id.contains("liq") -> "LIQ60: 24h"
                r.strategyType == "FIVE_EMA" || r.id.contains("15_60") -> "EMA5"
                r.strategyType == "NY_ORB" || r.id.contains("orb") -> "ORB15"
                else -> r.name.take(8)
            }
        }
        val pLabel = when {
            p.strategyType == "FIVE_EMA" || p.id.contains("15_60") -> "EMA5"
            p.strategyType == "LIQ_SWEEP" || p.id.contains("liq") -> "LIQ60"
            p.strategyType == "NY_ORB" || p.id.contains("orb") -> "ORB15"
            else -> p.name.take(8)
        }
        return NoTradeWindowInfo(
            title = "● $aLabel ACTIVE • $pLabel opens in",
            endsAtMs = nextZdt.toInstant().toEpochMilli(),
            partialActive = true
        )
    }
    if (activeNow.isNotEmpty()) return null

    val primaryRunner = enabledRunners.first()
    val sessFilter = primaryRunner.sessionFilter.uppercase()
    val isFourZone = primaryRunner.strategyType == "FOUR_ZONE"
    val (sessStartH, sessStartM) = when {
        isFourZone -> 12 to 30
        sessFilter == "LDN_NY" -> 13 to 0
        sessFilter == "NY" -> 18 to 0
        sessFilter == "TOKYO_LDN" -> 5 to 30
        else -> 0 to 0
    }
    val sessOpenLabel = "%02d:%02d IST".format(sessStartH, sessStartM)

    val sessZdt = if (isFourZone) {
        if (zdt.hour > 12 || (zdt.hour == 12 && zdt.minute >= 30)) zdt.toLocalDate() else zdt.toLocalDate().minusDays(1)
    } else {
        zdt.toLocalDate()
    }
    val sessDayKey = dayShort(sessZdt.dayOfWeek)
    if (sessDayKey in exclDays) {
        var nextActiveDate = sessZdt.plusDays(1)
        var guard = 0
        while (dayShort(nextActiveDate.dayOfWeek) in exclDays && guard < 7) {
            nextActiveDate = nextActiveDate.plusDays(1)
            guard++
        }
        val nextSessionMs = nextActiveDate.atTime(sessStartH, sessStartM, 0).atZone(ist).toInstant().toEpochMilli()
        if (nowMs < nextSessionMs) {
            val nextLabel = nextActiveDate.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
            return NoTradeWindowInfo(
                title = "⛔ NO-TRADE DAY (${sessDayKey.uppercase()}) — ${primaryRunner.name} • Next session $nextLabel $sessOpenLabel",
                endsAtMs = nextSessionMs
            )
        }
    }

    if (!isFourZone && sessFilter in setOf("LDN_NY", "NY", "TOKYO_LDN")) {
        val mDay = zdt.hour * 60 + zdt.minute
        val inSess = when (sessFilter) {
            "LDN_NY" -> mDay in (13 * 60)..(23 * 60 + 30)
            "NY" -> mDay >= 18 * 60 || mDay <= 2 * 60 + 30
            "TOKYO_LDN" -> mDay in (5 * 60 + 30)..(18 * 60 + 30)
            else -> true
        }
        if (!inSess) {
            var nextDate = if (mDay < sessStartH * 60 + sessStartM) zdt.toLocalDate() else zdt.toLocalDate().plusDays(1)
            var guard = 0
            while (dayShort(nextDate.dayOfWeek) in exclDays && guard < 7) {
                nextDate = nextDate.plusDays(1)
                guard++
            }
            val nextOpenMs = nextDate.atTime(sessStartH, sessStartM, 0).atZone(ist).toInstant().toEpochMilli()
            if (nowMs < nextOpenMs) {
                val sessRange = when (sessFilter) {
                    "LDN_NY" -> "13:00–23:30 IST"
                    "NY" -> "18:00–02:30 IST"
                    else -> "05:30–18:30 IST"
                }
                return NoTradeWindowInfo(
                    title = "⛔ OUTSIDE $sessFilter ($sessRange) — ${primaryRunner.name} paused",
                    endsAtMs = nextOpenMs
                )
            }
        }
    }

    if (curH in exclHours && exclHours.size < 24) {
        var startH = curH
        while (((startH - 1 + 24) % 24) in exclHours) {
            startH = (startH - 1 + 24) % 24
            if (startH == curH) break
        }
        var endSteps = 1
        while (((curH + endSteps) % 24) in exclHours && endSteps < 24) {
            endSteps++
        }
        val endZdt = zdt.withMinute(0).withSecond(0).withNano(0).plusHours(endSteps.toLong())
        val endsAtMs = endZdt.toInstant().toEpochMilli()
        if (nowMs < endsAtMs) {
            val endHourDisplay = (curH + endSteps) % 24
            val winLbl = "${"%02d:00".format(startH)}–${"%02d:00".format(endHourDisplay)} IST"
            return NoTradeWindowInfo(
                title = "⛔ NO-TRADE WINDOW ($winLbl) — New entries paused by live runner",
                endsAtMs = endsAtMs
            )
        }
    }

    return null
}

@Composable
fun NoTradeWindowBanner(
    autoStatus: Mt5AutoStatus?,
    perfExcludedHours: Set<Int> = emptySet(),
    perfExcludedWeekdays: Set<String> = emptySet(),
    excludeWeekends: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val lab = LocalLabColors.current
    var nowTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val activeInfo = resolveActiveNoTradeWindow(
        nowMs = nowTickMs,
        autoStatus = autoStatus,
        perfExcludedHours = perfExcludedHours,
        perfExcludedWeekdays = perfExcludedWeekdays,
        excludeWeekends = excludeWeekends
    )
    LaunchedEffect(activeInfo?.title, activeInfo?.endsAtMs) {
        while (activeInfo != null) {
            nowTickMs = System.currentTimeMillis()
            if (nowTickMs >= activeInfo.endsAtMs) break
            kotlinx.coroutines.delay(1000L)
        }
    }
    val visibleInfo = resolveActiveNoTradeWindow(
        nowMs = nowTickMs,
        autoStatus = autoStatus,
        perfExcludedHours = perfExcludedHours,
        perfExcludedWeekdays = perfExcludedWeekdays,
        excludeWeekends = excludeWeekends
    )
    if (visibleInfo != null && nowTickMs < visibleInfo.endsAtMs) {
        val remSec = ((visibleInfo.endsAtMs - nowTickMs) / 1000L).coerceAtLeast(0L)
        val hrs = remSec / 3600L
        val mins = (remSec % 3600L) / 60L
        val secs = remSec % 60L
        val timerLabel = if (hrs > 0L) {
            "${hrs}h ${"%02d".format(mins)}m ${"%02d".format(secs)}s"
        } else {
            "${mins}m ${"%02d".format(secs)}s"
        }
        Surface(
            color = if (visibleInfo.partialActive) lab.bullish.copy(alpha = 0.14f) else lab.tokyoPurple.copy(alpha = 0.16f),
            modifier = Modifier
                .fillMaxWidth()
                .let { if (onClick != null) it.clickable { onClick() } else it }
                .testTag("no_trade_window_banner")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp, horizontal = 8.dp)
            ) {
                Text(
                    text = visibleInfo.title,
                    fontFamily = MonoFont,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            velocity = 28.dp
                        )
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = timerLabel,
                    fontFamily = MonoFont,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
        androidx.compose.material3.HorizontalDivider(color = lab.tokyoPurple.copy(alpha = 0.35f), thickness = 1.dp)
    }
}

@Composable
fun LabSurfaceCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(LabSpacing.lg),
    content: @Composable ColumnScope.() -> Unit
) {
    val lab = LocalLabColors.current
    val shadowTint = if (lab.isDark) lab.accentCyan.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f)
    Card(
        modifier = modifier
            .widthIn(max = LabSpacing.contentMaxWidth)
            .shadow(4.dp, RoundedCornerShape(16.dp), ambientColor = shadowTint, spotColor = shadowTint),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, borderColor ?: lab.cardBorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(LabSpacing.sm),
            content = content
        )
    }
}

@Composable
fun LabPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color? = null,
    icon: ImageVector? = null,
    tag: String = ""
) {
    val lab = LocalLabColors.current
    val haptics = LocalHapticFeedback.current
    val bg = containerColor ?: lab.accentCyan
    val contentCol = if (lab.isDark) Color(0xFF061018) else Color.White
    val glowCol = bg.copy(alpha = 0.30f)
    Button(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = bg,
            contentColor = contentCol,
            disabledContainerColor = lab.panelElevated,
            disabledContentColor = lab.textLabel
        ),
        modifier = modifier
            .defaultMinSize(minHeight = LabSpacing.minTap)
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
            .then(
                if (enabled) {
                    Modifier
                        .shadow(8.dp, RoundedCornerShape(14.dp), ambientColor = glowCol, spotColor = glowCol)
                        .drawBehind {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.22f),
                                topLeft = Offset(2f, 1.5f),
                                size = androidx.compose.ui.geometry.Size(size.width - 4f, 1.5f),
                                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                            )
                        }
                } else Modifier
            )
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(LabSpacing.sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun LabEmptyState(
    icon: ImageVector,
    title: String,
    guidance: String,
    modifier: Modifier = Modifier,
    ctaLabel: String? = null,
    onCta: (() -> Unit)? = null
) {
    val lab = LocalLabColors.current
    LabSurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = LabSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(LabSpacing.sm)
        ) {
            Surface(
                shape = CircleShape,
                color = lab.accentTint,
                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.18f)),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(22.dp))
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = lab.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = guidance,
                style = MaterialTheme.typography.bodySmall,
                color = lab.textLabel,
                textAlign = TextAlign.Center
            )
            if (!ctaLabel.isNullOrBlank() && onCta != null) {
                Spacer(Modifier.height(LabSpacing.xs))
                LabPrimaryButton(text = ctaLabel, onClick = onCta)
            }
        }
    }
}

@Composable
fun LabSkeletonCard(
    modifier: Modifier = Modifier,
    heightDp: Int = 96
) {
    val lab = LocalLabColors.current
    val pulse by rememberInfiniteTransition(label = "skeletonPulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = lab.panelElevated.copy(alpha = pulse),
        border = BorderStroke(1.dp, lab.cardBorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
    ) {}
}

@Composable
fun LabPresetChipRow(
    presets: List<Pair<String, String>>,
    selectedValue: String,
    onSelect: (String) -> Unit,
    accentColor: Color? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm)
    ) {
        presets.forEach { (label, valStr) ->
            SelectablePill(
                label = label,
                selected = selectedValue == valStr,
                onClick = { onSelect(valStr) },
                accentColor = accentColor
            )
        }
    }
}

@Composable
fun PeakEndSummaryDialog(
    summary: PeakEndSummary,
    onDismiss: () -> Unit,
    onPrimaryAction: (() -> Unit)? = null
) {
    val lab = LocalLabColors.current
    val accent = if (summary.isPositive) lab.bullish else lab.accentCyan
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = lab.panelElevated,
        titleContentColor = lab.textPrimary,
        textContentColor = lab.textPrimary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LabSpacing.md)
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(LabSpacing.xs)) {
                    Text(summary.title, style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = summary.badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = LabSpacing.sm, vertical = LabSpacing.xs)
                        )
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LabSpacing.md)) {
                Text(
                    text = summary.headlineMetric,
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    color = accent
                )
                Text(
                    text = summary.summaryLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = lab.textBody
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = lab.accentTint,
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = summary.disciplineNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = lab.accentCyan,
                        modifier = Modifier.padding(LabSpacing.md)
                    )
                }
            }
        },
        confirmButton = {
            if (onPrimaryAction != null) {
                LabPrimaryButton(text = summary.nextActionLabel, onClick = onPrimaryAction)
            } else {
                LabPrimaryButton(text = "Done", onClick = onDismiss)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = LabSpacing.minTap)) {
                Text("Dismiss", color = lab.textLabel)
            }
        }
    )
}
