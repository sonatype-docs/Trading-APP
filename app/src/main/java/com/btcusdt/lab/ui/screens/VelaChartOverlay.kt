package com.btcusdt.lab.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AdsClick
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.RawTradeLeg
import com.btcusdt.lab.model.ThemeMode
import com.btcusdt.lab.model.Timeframe
import com.btcusdt.lab.model.TimezoneMode
import com.btcusdt.lab.model.VelaDrawing
import com.btcusdt.lab.model.VelaDrawingTool
import com.btcusdt.lab.model.ZonePlan
import com.btcusdt.lab.ui.components.fmtPrice
import com.btcusdt.lab.ui.theme.LabColors
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class RadialWheelItem(
    val id: String,
    val label: String,
    val timeframe: Timeframe? = null
)

internal val WHEEL_ITEMS = listOf(
    RadialWheelItem("1m", "1m", Timeframe.M1),
    RadialWheelItem("3m", "3m", Timeframe.M3),
    RadialWheelItem("5m", "5m", Timeframe.M5),
    RadialWheelItem("15m", "15m", Timeframe.M15),
    RadialWheelItem("30m", "30m", Timeframe.M30),
    RadialWheelItem("1H", "1H", Timeframe.H1),
    RadialWheelItem("4H", "4H", Timeframe.H4),
    RadialWheelItem("1D", "1D", Timeframe.D1),
    RadialWheelItem("Auto", "Auto", Timeframe.AUTO),
    RadialWheelItem("ALL_TF", "All TF"),
    RadialWheelItem("LAYERS", "Layers"),
    RadialWheelItem("LATEST", "Latest")
)

private val reusableWatermarkPaint = Paint().apply {
    isAntiAlias = true
    textAlign = Paint.Align.CENTER
    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
}

private val reusablePillPaint = Paint().apply {
    isAntiAlias = true
    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
}

internal fun DrawScope.drawVelaWatermarkAndLogo(
    symbol: MarketSymbol,
    tfLabel: String,
    plotW: Float,
    plotH: Float,
    lab: LabColors
) {
    // Center symbol/timeframe watermark like Vela chart
    reusableWatermarkPaint.color = lab.textMuted.copy(alpha = 0.14f).toArgb()
    reusableWatermarkPaint.textSize = 26.sp.toPx()
    drawContext.canvas.nativeCanvas.drawText(
        "${symbol.symbol} • $tfLabel",
        plotW / 2f,
        plotH * 0.52f,
        reusableWatermarkPaint
    )

    // Bottom-left Vela "V" monogram mark
    val vx = 14.dp.toPx()
    val vy = plotH - 22.dp.toPx()
    val vSize = 15.dp.toPx()
    val vPath = Path().apply {
        moveTo(vx, vy)
        lineTo(vx + vSize * 0.5f, vy + vSize)
        lineTo(vx + vSize, vy)
    }
    drawPath(
        path = vPath,
        color = lab.textPrimary.copy(alpha = 0.72f),
        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
    )
}

internal fun DrawScope.drawEmaLines(
    ema3: DoubleArray,
    ema20: DoubleArray,
    ema50: DoubleArray,
    ema200: DoubleArray,
    firstVis: Int,
    lastVis: Int,
    xForIndex: (Float) -> Float,
    yForPrice: (Double) -> Float,
    plotH: Float
) {
    if (firstVis >= lastVis) return
    fun plotArr(arr: DoubleArray, color: Color, strokeWidth: Float) {
        if (arr.size <= lastVis) return
        val path = Path()
        var started = false
        for (i in firstVis..lastVis) {
            val v = arr[i]
            if (!v.isFinite() || v <= 0.0) continue
            val x = xForIndex(i.toFloat())
            val y = yForPrice(v).coerceIn(-40f, plotH + 40f)
            if (!started) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
        }
        if (started) drawPath(path, color = color, style = Stroke(width = strokeWidth))
    }
    plotArr(ema3, Color(0xFF38BDF8), 1.8f)
    plotArr(ema20, Color(0xFF2962FF), 1.6f)
    plotArr(ema50, Color(0xFFFF9800), 1.6f)
    plotArr(ema200, Color(0xFFAB47BC), 2.2f)
}

internal fun DrawScope.drawVelaPill(
    text: String,
    x: Float,
    y: Float,
    bgColor: Color,
    textColor: Color = Color.White,
    plotW: Float,
    plotH: Float,
    borderColor: Color? = null
) {
    reusablePillPaint.color = textColor.toArgb()
    reusablePillPaint.textSize = 8.8.sp.toPx()
    val w = reusablePillPaint.measureText(text) + 10.dp.toPx()
    val h = 15.dp.toPx()
    val px = x.coerceIn(4f, (plotW - w - 4f).coerceAtLeast(4f))
    val py = (y - h / 2f).coerceIn(4f, (plotH - h - 4f).coerceAtLeast(4f))
    drawRect(color = bgColor.copy(alpha = 0.94f), topLeft = Offset(px, py), size = Size(w, h))
    if (borderColor != null) {
        drawRect(color = borderColor.copy(alpha = 0.9f), topLeft = Offset(px, py), size = Size(w, h), style = Stroke(width = 1.2f))
    }
    drawContext.canvas.nativeCanvas.drawText(text, px + 5.dp.toPx(), py + h * 0.74f, reusablePillPaint)
}

internal fun DrawScope.drawUserVelaDrawings(
    drawings: List<VelaDrawing>,
    pendingAnchor: Pair<Long, Double>?,
    xForTime: (Long) -> Float,
    yForPrice: (Double) -> Float,
    plotW: Float,
    plotH: Float,
    decimals: Int,
    lab: LabColors,
    candleStepPx: Float = 8f
) {
    val fmt = "%.${decimals}f"
    for (d in drawings) {
        val x1 = xForTime(d.t1Ms)
        val y1 = yForPrice(d.p1)
        val x2 = xForTime(d.t2Ms)
        val y2 = yForPrice(d.p2)

        when (d.tool) {
            VelaDrawingTool.HORIZONTAL -> {
                val py = y1.coerceIn(0f, plotH)
                drawLine(
                    color = lab.accentCyan,
                    start = Offset(0f, py),
                    end = Offset(plotW, py),
                    strokeWidth = 1.8f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                )
                drawVelaPill("H ${fmt.format(d.p1)}", plotW - 95.dp.toPx(), py, lab.accentCyan, Color.Black, plotW, plotH)
            }
            VelaDrawingTool.TRENDLINE -> {
                drawLine(lab.warningAmber, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.2f)
                drawCircle(lab.warningAmber, radius = 4.5f, center = Offset(x1, y1))
                drawCircle(lab.warningAmber, radius = 4.5f, center = Offset(x2, y2))
                val diff = d.p2 - d.p1
                val pct = if (d.p1 != 0.0) (diff / d.p1) * 100.0 else 0.0
                drawVelaPill(
                    "${if (diff >= 0) "+" else ""}${fmt.format(diff)} (${"%.2f".format(pct)}%)",
                    (x1 + x2) / 2f,
                    (y1 + y2) / 2f - 10.dp.toPx(),
                    lab.panelElevated,
                    lab.warningAmber,
                    plotW,
                    plotH
                )
            }
            VelaDrawingTool.FIBONACCI -> {
                val anchorRightX = max(x1, x2).coerceIn(0f, plotW)
                val extRightX = (anchorRightX + 20f * candleStepPx).coerceIn(minOf(anchorRightX + 40f, plotW), plotW)
                val lowP = min(d.p1, d.p2)
                val highP = max(d.p1, d.p2)
                val span = (highP - lowP).coerceAtLeast(1e-6)
                val redCol = Color(0xFFF23645)
                val fibDash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                // Dashed anchor connector between Point 1 and Point 2
                drawLine(
                    color = lab.textSecondary.copy(alpha = 0.7f),
                    start = Offset(x1.coerceIn(0f, plotW), y1.coerceIn(0f, plotH)),
                    end = Offset(x2.coerceIn(0f, plotW), y2.coerceIn(0f, plotH)),
                    strokeWidth = 1.4f,
                    pathEffect = fibDash
                )
                val fibLevels = listOf(2.5, 1.5, -0.5, -1.5)
                fibLevels.forEach { lvl ->
                    val price = lowP + span * lvl
                    val py = yForPrice(price).coerceIn(0f, plotH)
                    drawLine(redCol, Offset(anchorRightX, py), Offset(extRightX, py), strokeWidth = 1.8f)
                    val lvlStr = if (lvl % 1.0 == 0.0) "${lvl.toInt()}" else "${"%.1f".format(lvl)}"
                    drawVelaPill(
                        "$lvlStr (${fmt.format(price)})",
                        (anchorRightX - 118f).coerceAtLeast(4f),
                        py - 10f,
                        redCol.copy(alpha = 0.88f),
                        Color.White,
                        plotW,
                        plotH
                    )
                }
            }
            VelaDrawingTool.LONG_BOX, VelaDrawingTool.SHORT_BOX -> {
                val isLong = d.tool == VelaDrawingTool.LONG_BOX
                val leftX = min(x1, x2).coerceIn(0f, plotW)
                val rightX = max(x1, x2).coerceIn(minOf(leftX + 56f, plotW), plotW)
                val entryP = d.p1
                val slDist = abs(d.p2 - entryP).coerceAtLeast(entryP * 0.002)
                val slP = if (isLong) min(d.p2, entryP - entryP * 0.0005) else max(d.p2, entryP + entryP * 0.0005)
                val tpP = d.tpPrice ?: if (isLong) entryP + slDist * 2.0 else entryP - slDist * 2.0
                val riskPts = abs(entryP - slP).coerceAtLeast(1e-6)
                val rewardPts = abs(tpP - entryP)
                val rr = rewardPts / riskPts
                val riskUsd = d.riskUsd.coerceAtLeast(1.0)
                val rewardUsd = riskUsd * rr
                val qtyBtc = riskUsd / riskPts

                val yE = yForPrice(entryP).coerceIn(0f, plotH)
                val yS = yForPrice(slP).coerceIn(0f, plotH)
                val yT = yForPrice(tpP).coerceIn(0f, plotH)

                drawRect(
                    color = lab.bullish.copy(alpha = 0.24f),
                    topLeft = Offset(leftX, min(yE, yT)),
                    size = Size(rightX - leftX, abs(yT - yE).coerceAtLeast(2f))
                )
                drawRect(
                    color = lab.bullish.copy(alpha = 0.85f),
                    topLeft = Offset(leftX, min(yE, yT)),
                    size = Size(rightX - leftX, abs(yT - yE).coerceAtLeast(2f)),
                    style = Stroke(width = 1.2f)
                )
                drawRect(
                    color = lab.bearish.copy(alpha = 0.24f),
                    topLeft = Offset(leftX, min(yE, yS)),
                    size = Size(rightX - leftX, abs(yS - yE).coerceAtLeast(2f))
                )
                drawRect(
                    color = lab.bearish.copy(alpha = 0.85f),
                    topLeft = Offset(leftX, min(yE, yS)),
                    size = Size(rightX - leftX, abs(yS - yE).coerceAtLeast(2f)),
                    style = Stroke(width = 1.2f)
                )
                drawLine(lab.textPrimary, Offset(leftX, yE), Offset(rightX, yE), strokeWidth = 1.8f)

                // Interactive circular drag handles (Entry, TP, SL)
                drawCircle(Color.White, radius = 7.5f, center = Offset(leftX, yE))
                drawCircle(lab.accentCyan, radius = 5.5f, center = Offset(leftX, yE))
                drawCircle(Color.White, radius = 7.5f, center = Offset(rightX, yT))
                drawCircle(lab.bullish, radius = 5.5f, center = Offset(rightX, yT))
                drawCircle(Color.White, radius = 7.5f, center = Offset(rightX, yS))
                drawCircle(lab.bearish, radius = 5.5f, center = Offset(rightX, yS))

                drawVelaPill(
                    "TP ${fmt.format(tpP)} (+$${"%.0f".format(rewardUsd)})",
                    leftX + 4f, yT, lab.bullish, Color.Black, plotW, plotH
                )
                drawVelaPill(
                    "${if (isLong) "LONG" else "SHORT"} 1:${"%.2f".format(rr)} • ${"%.4f".format(qtyBtc)} BTC",
                    leftX + 4f, yE, lab.accentCyan, Color.Black, plotW, plotH
                )
                drawVelaPill(
                    "SL ${fmt.format(slP)} (-$${"%.0f".format(riskUsd)})",
                    leftX + 4f, yS, lab.bearish, Color.White, plotW, plotH
                )
            }
            VelaDrawingTool.MEASURE -> {
                val leftX = min(x1, x2)
                val rightX = max(x1, x2)
                val topY = min(y1, y2)
                val botY = max(y1, y2)
                drawRect(
                    color = lab.accentCyan.copy(alpha = 0.16f),
                    topLeft = Offset(leftX, topY),
                    size = Size((rightX - leftX).coerceAtLeast(4f), (botY - topY).coerceAtLeast(4f))
                )
                drawRect(
                    color = lab.accentCyan,
                    topLeft = Offset(leftX, topY),
                    size = Size((rightX - leftX).coerceAtLeast(4f), (botY - topY).coerceAtLeast(4f)),
                    style = Stroke(width = 1.4f)
                )
                val diff = d.p2 - d.p1
                val pct = if (d.p1 != 0.0) (diff / d.p1) * 100.0 else 0.0
                val mins = abs(d.t2Ms - d.t1Ms) / 60_000L
                drawVelaPill(
                    "${if (diff >= 0) "+" else ""}${fmt.format(diff)} (${"%.2f".format(pct)}%) • ${mins}m",
                    (leftX + rightX) / 2f - 40f,
                    topY - 10.dp.toPx(),
                    lab.accentCyan,
                    Color.Black,
                    plotW,
                    plotH
                )
            }
            VelaDrawingTool.CURSOR -> Unit
        }
    }

    pendingAnchor?.let { (tMs, price) ->
        val px = xForTime(tMs).coerceIn(0f, plotW)
        val py = yForPrice(price).coerceIn(0f, plotH)
        drawCircle(lab.accentCyan, radius = 6.dp.toPx(), center = Offset(px, py))
        drawCircle(Color.White, radius = 3.dp.toPx(), center = Offset(px, py))
    }
}

@Composable
internal fun VelaDrawingEdgeHandle(
    activeTool: VelaDrawingTool,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    val bg = if (lab.isDark) Color.Black else lab.panelBg
    val borderCol = if (lab.isDark) Color.White.copy(alpha = 0.45f) else lab.subtleBorder
    val iconCol = if (lab.isDark) Color.White else if (activeTool != VelaDrawingTool.CURSOR) lab.accentCyan else lab.textPrimary
    Surface(
        shape = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp),
        color = bg.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, borderCol),
        shadowElevation = 4.dp,
        modifier = modifier
            .clickable(onClick = onExpand)
            .testTag("drawing_toolbar_handle")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Expand drawing toolbar",
                tint = iconCol,
                modifier = Modifier.size(14.dp)
            )
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = lab.textPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
internal fun VelaDrawingToolbar(
    activeTool: VelaDrawingTool,
    showDrawings: Boolean,
    hasUserDrawings: Boolean,
    snapToOhlc: Boolean = false,
    indicatorsEnabled: Boolean = false,
    replayActive: Boolean = false,
    customPaletteEnabled: Boolean = false,
    orderBoardOpen: Boolean = false,
    themeMode: ThemeMode = ThemeMode.DARK_NAVY,
    onSelectTool: (VelaDrawingTool) -> Unit,
    onToggleShowDrawings: () -> Unit,
    onToggleSnap: () -> Unit = {},
    onUndoDrawing: () -> Unit = {},
    onClearDrawings: () -> Unit,
    onOpenIndicators: () -> Unit = {},
    onToggleReplay: () -> Unit = {},
    onOpenPalette: () -> Unit = {},
    onToggleOrderBoard: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    val chromeAccent = if (lab.isDark) Color.White else lab.accentCyan
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = lab.panelBg.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, lab.subtleBorder),
        shadowElevation = 6.dp,
        modifier = modifier.testTag("vela_drawing_toolbar")
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ToolButton(Icons.Default.ChevronLeft, "Collapse drawing toolbar", false, tintOverride = chromeAccent) {
                onCollapse()
            }
            HorizontalDivider(color = lab.subtleBorder, modifier = Modifier.width(24.dp).padding(vertical = 1.dp))
            ToolButton(Icons.Default.AdsClick, "Cursor / Pan", activeTool == VelaDrawingTool.CURSOR) { onSelectTool(VelaDrawingTool.CURSOR) }
            ToolButton(Icons.AutoMirrored.Filled.ShowChart, "Trendline", activeTool == VelaDrawingTool.TRENDLINE) { onSelectTool(VelaDrawingTool.TRENDLINE) }
            ToolButton(Icons.Default.HorizontalRule, "Horizontal Line", activeTool == VelaDrawingTool.HORIZONTAL) { onSelectTool(VelaDrawingTool.HORIZONTAL) }
            ToolButton(Icons.Default.ViewStream, "Fib Retracement", activeTool == VelaDrawingTool.FIBONACCI) { onSelectTool(VelaDrawingTool.FIBONACCI) }
            ToolButton(Icons.AutoMirrored.Filled.TrendingUp, "Long R:R Box", activeTool == VelaDrawingTool.LONG_BOX) { onSelectTool(VelaDrawingTool.LONG_BOX) }
            ToolButton(Icons.AutoMirrored.Filled.TrendingDown, "Short R:R Box", activeTool == VelaDrawingTool.SHORT_BOX) { onSelectTool(VelaDrawingTool.SHORT_BOX) }
            ToolButton(Icons.Default.Straighten, "Measure Range", activeTool == VelaDrawingTool.MEASURE) { onSelectTool(VelaDrawingTool.MEASURE) }
            HorizontalDivider(color = lab.subtleBorder, modifier = Modifier.width(24.dp).padding(vertical = 2.dp))
            ToolButton(Icons.Default.MyLocation, "Snap to OHLC", snapToOhlc) { onToggleSnap() }
            ToolButton(
                if (showDrawings) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                "Toggle Drawings",
                showDrawings
            ) { onToggleShowDrawings() }
            if (hasUserDrawings) {
                ToolButton(Icons.AutoMirrored.Filled.Undo, "Undo Last Drawing", false, tintOverride = lab.warningAmber) {
                    onUndoDrawing()
                }
                ToolButton(Icons.Default.DeleteOutline, "Clear User Drawings", false, tintOverride = lab.bearish) {
                    onClearDrawings()
                }
            }
            HorizontalDivider(color = lab.subtleBorder, modifier = Modifier.width(24.dp).padding(vertical = 2.dp))
            ToolButton(Icons.Default.Tune, "Indicators & Event Filters", indicatorsEnabled) { onOpenIndicators() }
            ToolButton(
                Icons.Default.PlayCircle,
                "Bar Replay & Paper Trader",
                replayActive,
                tintOverride = if (replayActive) lab.warningAmber else null
            ) { onToggleReplay() }
            ToolButton(
                Icons.Default.Palette,
                "Custom Candle & Theme Palette",
                customPaletteEnabled,
                tintOverride = if (customPaletteEnabled) lab.tokyoPurple else null
            ) { onOpenPalette() }
            ToolButton(Icons.Default.TableChart, "Toggle B/C Order Board", orderBoardOpen) { onToggleOrderBoard() }
            val themeIcon = when (themeMode) {
                ThemeMode.LIGHT -> Icons.Default.LightMode
                ThemeMode.DARK_NAVY -> Icons.Default.DarkMode
                ThemeMode.PURE_AMOLED -> Icons.Default.Contrast
                ThemeMode.CATPPUCCIN_MOCHA -> Icons.Default.DarkMode
            }
            val themeTint = when (themeMode) {
                ThemeMode.LIGHT -> Color(0xFFF59E0B)
                ThemeMode.DARK_NAVY -> lab.accentCyan
                ThemeMode.PURE_AMOLED -> Color(0xFF00F0FF)
                ThemeMode.CATPPUCCIN_MOCHA -> Color(0xFFCBA6F7)
            }
            ToolButton(themeIcon, "Switch Theme", false, tintOverride = themeTint) { onToggleTheme() }
        }
    }
}

@Composable
private fun ToolButton(
    icon: ImageVector,
    description: String,
    selected: Boolean,
    tintOverride: Color? = null,
    onClick: () -> Unit
) {
    val lab = LocalLabColors.current
    val activeAccent = if (lab.isDark) Color.White else lab.accentCyan
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = if (selected) activeAccent.copy(alpha = 0.22f) else Color.Transparent,
        modifier = Modifier
            .size(34.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = tintOverride ?: if (selected) activeAccent else lab.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun VelaTimelineBar(
    candles: List<Candle>,
    firstVisProvider: () -> Int,
    lastVisProvider: () -> Int,
    timezone: TimezoneMode,
    alertCount: Int = 0,
    replayActive: Boolean = false,
    onSelectRangeDays: (Int) -> Unit,
    onOpenSessionPicker: () -> Unit,
    onOpenAlerts: () -> Unit = {},
    onToggleReplay: () -> Unit = {}
) {
    val lab = LocalLabColors.current

    Surface(color = lab.panelBg) {
        Column {
            HorizontalDivider(color = lab.subtleBorder)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("1D" to 1, "1W" to 7, "1M" to 30, "1Y" to 365, "5Y" to 1825).forEach { (lbl, days) ->
                        Text(
                            text = lbl,
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lab.textSecondary,
                            modifier = Modifier
                                .clickable { onSelectRangeDays(days) }
                                .padding(horizontal = 5.dp, vertical = 4.dp)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clickable(onClick = onOpenSessionPicker)
                            .padding(horizontal = 5.dp, vertical = 4.dp)
                            .testTag("chart_session_jump_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = "Jump to session date",
                            tint = lab.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .clickable(onClick = onOpenAlerts)
                            .padding(horizontal = 5.dp, vertical = 4.dp)
                            .testTag("active_alerts_chip")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = "Price alerts",
                            tint = if (alertCount > 0) lab.warningAmber else lab.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        if (alertCount > 0) {
                            Text(
                                text = alertCount.toString(),
                                fontFamily = MonoFont,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = lab.warningAmber
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (replayActive) lab.accentCyan.copy(alpha = 0.22f) else lab.panelElevated,
                        border = BorderStroke(1.dp, if (replayActive) lab.accentCyan else lab.subtleBorder),
                        modifier = Modifier
                            .clickable(onClick = onToggleReplay)
                            .testTag("timeline_replay_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = "Bar Replay",
                                tint = if (replayActive) lab.accentCyan else lab.textPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (replayActive) "Replay ON" else "Replay",
                                fontFamily = MonoFont,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (replayActive) lab.accentCyan else lab.textPrimary
                            )
                        }
                    }
                }
                TimelineSpanLabel(
                    candles = candles,
                    firstVisProvider = firstVisProvider,
                    lastVisProvider = lastVisProvider,
                    timezone = timezone
                )
            }
        }
    }
}

@Composable
private fun TimelineSpanLabel(
    candles: List<Candle>,
    firstVisProvider: () -> Int,
    lastVisProvider: () -> Int,
    timezone: TimezoneMode
) {
    val lab = LocalLabColors.current
    val fmt = remember(timezone) {
        DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(
            if (timezone == TimezoneMode.IST) ZoneOffset.ofHoursMinutes(5, 30) else ZoneOffset.UTC
        )
    }
    val spanTextState = remember(candles, timezone) {
        androidx.compose.runtime.derivedStateOf {
            if (candles.isNotEmpty()) {
                val f = candles[firstVisProvider().coerceIn(0, candles.lastIndex)].openTimeMs
                val l = candles[lastVisProvider().coerceIn(0, candles.lastIndex)].openTimeMs
                "${fmt.format(Instant.ofEpochMilli(f))} → ${fmt.format(Instant.ofEpochMilli(l))} ${timezone.label}"
            } else "No candles"
        }
    }

    Text(
        text = spanTextState.value,
        fontFamily = MonoFont,
        fontSize = 9.5.sp,
        color = lab.textMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
internal fun FloatingMiniChip(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    val lab = LocalLabColors.current
    val chromeTint = if (lab.isDark) Color.White else lab.accentCyan
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = lab.panelElevated.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, lab.subtleBorder),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = chromeTint, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, fontFamily = MonoFont, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = lab.textPrimary)
        }
    }
}

@Composable
internal fun OrderBoardCard(
    plans: List<ZonePlan>,
    positions: List<AccountedPosition>,
    openLegs: List<RawTradeLeg> = emptyList(),
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Full-width high-contrast AMOLED black card; B & C zones only, no Side column, green/red Z names
    val cardBg = Color.Black.copy(alpha = 0.97f)
    val cardBorder = Color.White.copy(alpha = 0.45f)
    val textBright = Color.White
    val headerMuted = Color.White.copy(alpha = 0.85f)
    val buyGreen = Color(0xFF22C55E)
    val sellRed = Color(0xFFEF4444)
    val warnAmber = Color(0xFFFBBF24)

    val bcPlans = remember(plans) {
        plans
            .filter { it.zone == "B" || it.zone == "C" }
            .distinctBy { it.zone }
            .sortedBy { it.zone }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("order_board_popup"),
        shape = RoundedCornerShape(10.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        shadowElevation = 10.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "B/C Order Board (Active Session)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = textBright
                )
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close orders popup",
                    tint = textBright,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(onClick = onDismiss)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BoardWeightCell("Z", Modifier.weight(0.45f), headerMuted, bold = true)
                BoardWeightCell("Entry", Modifier.weight(1.30f), headerMuted, bold = true)
                BoardWeightCell("SL", Modifier.weight(1.30f), headerMuted, bold = true)
                BoardWeightCell("TP", Modifier.weight(1.30f), headerMuted, bold = true)
                BoardWeightCell("Status", Modifier.weight(1.05f), headerMuted, bold = true, align = TextAlign.End)
            }
            HorizontalDivider(color = cardBorder, modifier = Modifier.padding(vertical = 5.dp))
            if (bcPlans.isEmpty()) {
                Text("No active B/C zone plans", style = MaterialTheme.typography.labelSmall, color = headerMuted)
            } else {
                bcPlans.forEach { p ->
                    val matched = positions.firstOrNull { it.id == p.id }
                    val openMatch = if (matched == null) openLegs.firstOrNull { it.id == p.id } else null
                    val status = when {
                        matched != null -> matched.outcome.label
                        openMatch != null -> "OPEN"
                        else -> "PENDING"
                    }
                    val zoneColor = if (p.isBuy) buyGreen else sellRed
                    val statusCol = when {
                        matched != null -> when {
                            matched.reportedPnl > 0 -> buyGreen
                            matched.reportedPnl < 0 -> sellRed
                            else -> warnAmber
                        }
                        openMatch != null -> warnAmber
                        else -> textBright
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BoardWeightCell(p.zone, Modifier.weight(0.45f), zoneColor, bold = true)
                        BoardWeightCell(fmtPrice(p.entryPrice), Modifier.weight(1.30f), textBright, bold = true)
                        BoardWeightCell(fmtPrice(p.stopPrice), Modifier.weight(1.30f), sellRed, bold = true)
                        BoardWeightCell(fmtPrice(p.targetPrice), Modifier.weight(1.30f), buyGreen, bold = true)
                        BoardWeightCell(status, Modifier.weight(1.05f), statusCol, bold = true, align = TextAlign.End)
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardWeightCell(
    text: String,
    modifier: Modifier,
    color: Color,
    bold: Boolean = false,
    align: TextAlign = TextAlign.Start
) {
    Text(
        text = text,
        fontFamily = MonoFont,
        fontSize = 10.5.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = color,
        textAlign = align,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier
    )
}

@Composable
internal fun RadialActionWheel(
    centerPx: Offset,
    activeTfLabel: String,
    onDismiss: () -> Unit,
    onSelectItem: (RadialWheelItem) -> Unit
) {
    val lab = LocalLabColors.current
    val wheelAccent = if (lab.isDark) Color.White else lab.accentCyan
    val density = LocalDensity.current
    val outerRadiusDp = 114.dp
    val innerRadiusDp = 38.dp
    val outerPx = with(density) { outerRadiusDp.toPx() }
    val innerPx = with(density) { innerRadiusDp.toPx() }
    val wheelSizeDp = outerRadiusDp * 2 + 12.dp

    val spawnScale = remember(centerPx) { Animatable(0.14f) }
    LaunchedEffect(centerPx) {
        spawnScale.snapTo(0.14f)
        spawnScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.62f,
                stiffness = Spring.StiffnessMedium
            )
        )
    }
    val txtPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val dx = down.position.x - centerPx.x
                    val dy = down.position.y - centerPx.y
                    val dist = hypotCompat(dx, dy)
                    down.consume()
                    if (dist < innerPx || dist > outerPx + 24f) {
                        onDismiss()
                    } else {
                        val angle = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI) + 360.0 + 90.0 + 15.0) % 360.0
                        val seg = ((angle / 30.0).toInt()).coerceIn(0, WHEEL_ITEMS.lastIndex)
                        onSelectItem(WHEEL_ITEMS[seg])
                    }
                }
            }
            .testTag("radial_action_wheel")
    ) {
        val halfPx = with(density) { (wheelSizeDp / 2).toPx() }
        Box(
            modifier = Modifier
                .offset { IntOffset((centerPx.x - halfPx).roundToInt(), (centerPx.y - halfPx).roundToInt()) }
                .size(wheelSizeDp)
                .graphicsLayer {
                    val s = spawnScale.value
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin.Center
                    alpha = ((s - 0.10f) / 0.55f).coerceIn(0f, 1f)
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                drawCircle(color = lab.panelBg.copy(alpha = 0.96f), radius = outerPx, center = c)
                drawCircle(color = wheelAccent.copy(alpha = 0.72f), radius = outerPx, center = c, style = Stroke(width = 2.dp.toPx()))

                val segCount = WHEEL_ITEMS.size
                val sweep = 360f / segCount
                val labelRadius = (outerPx + innerPx) / 2f
                txtPaint.textSize = 11.sp.toPx()

                for (i in 0 until segCount) {
                    val item = WHEEL_ITEMS[i]
                    val startDeg = -90f - sweep / 2f + i * sweep
                    val radBoundary = Math.toRadians(startDeg.toDouble())
                    drawLine(
                        color = lab.subtleBorder,
                        start = Offset(c.x + (innerPx * cos(radBoundary)).toFloat(), c.y + (innerPx * sin(radBoundary)).toFloat()),
                        end = Offset(c.x + (outerPx * cos(radBoundary)).toFloat(), c.y + (outerPx * sin(radBoundary)).toFloat()),
                        strokeWidth = 1.2f
                    )
                    val isActive = item.label.equals(activeTfLabel, ignoreCase = true)
                    if (isActive) {
                        drawArc(
                            color = wheelAccent.copy(alpha = 0.25f),
                            startAngle = startDeg,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = Offset(c.x - outerPx, c.y - outerPx),
                            size = Size(outerPx * 2, outerPx * 2)
                        )
                    }
                    val midRad = Math.toRadians((-90.0 + i * sweep))
                    val lx = c.x + (labelRadius * cos(midRad)).toFloat()
                    val ly = c.y + (labelRadius * sin(midRad)).toFloat() + 4.dp.toPx()
                    txtPaint.color = when {
                        isActive -> wheelAccent.toArgb()
                        item.timeframe == null -> lab.warningAmber.toArgb()
                        else -> lab.textPrimary.toArgb()
                    }
                    drawContext.canvas.nativeCanvas.drawText(item.label, lx, ly, txtPaint)
                }
                drawCircle(color = lab.panelElevated, radius = innerPx, center = c)
                drawCircle(color = wheelAccent, radius = innerPx, center = c, style = Stroke(width = 1.8.dp.toPx()))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(activeTfLabel, fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = wheelAccent)
                Text("CLOSE", fontFamily = MonoFont, fontSize = 8.5.sp, color = lab.textMuted)
            }
        }
    }
}

private fun hypotCompat(dx: Float, dy: Float): Float = kotlin.math.hypot(dx, dy)
