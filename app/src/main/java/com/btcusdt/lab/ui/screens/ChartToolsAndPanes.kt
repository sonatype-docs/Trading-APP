package com.btcusdt.lab.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.engine.ComputedIndicators
import com.btcusdt.lab.engine.IndicatorSettings
import com.btcusdt.lab.engine.PaperOrderType
import com.btcusdt.lab.engine.ReplayState
import com.btcusdt.lab.model.CustomThemePalette
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.components.fmtPrice
import com.btcusdt.lab.ui.components.fmtUsd
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndicatorsModalSheet(
    settings: IndicatorSettings,
    showMacroEvents: Boolean,
    priceTouchEnabled: Boolean,
    onUpdate: ((IndicatorSettings) -> IndicatorSettings) -> Unit,
    onToggleMacroEvents: () -> Unit,
    onTogglePriceTouch: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val lab = LocalLabColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lab.panelBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Technical Indicators & Chart Extras", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
            Text("TradingView-style chart overlays and stacked oscillator sub-panes", style = MaterialTheme.typography.labelSmall, color = lab.accentCyan)
            HorizontalDivider(color = lab.subtleBorder)

            Text("Main Chart Overlays", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan, fontWeight = FontWeight.Bold)
            IndicatorSwitchRow("VWAP (Daily UTC Anchored)", settings.showVwap) { onUpdate { it.copy(showVwap = !it.showVwap) } }
            IndicatorSwitchRow("Bollinger Bands (20, 2.0)", settings.showBollinger) { onUpdate { it.copy(showBollinger = !it.showBollinger) } }
            IndicatorSwitchRow("Supertrend (ATR 10, 3.0)", settings.showSupertrend) { onUpdate { it.copy(showSupertrend = !it.showSupertrend) } }
            IndicatorSwitchRow("ATR Bands (14, 1.5x)", settings.showAtrBands) { onUpdate { it.copy(showAtrBands = !it.showAtrBands) } }

            HorizontalDivider(color = lab.subtleBorder)
            Text("Oscillator Sub-Panes", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan, fontWeight = FontWeight.Bold)
            IndicatorSwitchRow("RSI (14) • 70/30 Levels", settings.showRsi) { onUpdate { it.copy(showRsi = !it.showRsi) } }
            IndicatorSwitchRow("MACD (12, 26, 9) • Histogram", settings.showMacd) { onUpdate { it.copy(showMacd = !it.showMacd) } }
            IndicatorSwitchRow("Stochastic (14, 3, 3) • %K / %D", settings.showStochastic) { onUpdate { it.copy(showStochastic = !it.showStochastic) } }

            HorizontalDivider(color = lab.subtleBorder)
            Text("Events & Live Push Alerts", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan, fontWeight = FontWeight.Bold)
            IndicatorSwitchRow("Economic Calendar (FOMC / CPI / NFP)", showMacroEvents) { onToggleMacroEvents() }
            IndicatorSwitchRow("Price & Zone Touch Push Notifications", priceTouchEnabled) { onTogglePriceTouch(!priceTouchEnabled) }
        }
    }
}

@Composable
private fun IndicatorSwitchRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    val lab = LocalLabColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = lab.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThemePaletteModalSheet(
    palette: CustomThemePalette,
    onUpdatePalette: ((CustomThemePalette) -> CustomThemePalette) -> Unit,
    onDismiss: () -> Unit
) {
    val lab = LocalLabColors.current
    val bullChoices = listOf(0xFF10B981L, 0xFF26A69AL, 0xFF22C55EL, 0xFF00E676L, 0xFF06B6D4L)
    val bearChoices = listOf(0xFFEF4444L, 0xFFF23645L, 0xFFE11D48L, 0xFFF97316L, 0xFFEC4899L)
    val accChoices = listOf(0xFF38BDF8L, 0xFF00F0FFL, 0xFF818CF8L, 0xFFFBBF24L, 0xFFA855F7L)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lab.panelBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Custom Theme & Candle Palette", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    Text("Customize candle colors, session opacity & grid contrast", style = MaterialTheme.typography.labelSmall, color = lab.accentCyan)
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = palette.enabled,
                    onCheckedChange = { enabled -> onUpdatePalette { it.copy(enabled = enabled) } }
                )
            }
            HorizontalDivider(color = lab.subtleBorder)

            ColorSwatchRow("Bullish Candle Color", bullChoices, palette.bullishHex) { hex ->
                onUpdatePalette { it.copy(enabled = true, bullishHex = hex) }
            }
            ColorSwatchRow("Bearish Candle Color", bearChoices, palette.bearishHex) { hex ->
                onUpdatePalette { it.copy(enabled = true, bearishHex = hex) }
            }
            ColorSwatchRow("Accent Highlight Color", accChoices, palette.accentHex) { hex ->
                onUpdatePalette { it.copy(enabled = true, accentHex = hex) }
            }

            OpacitySliderRow("Tokyo Session Opacity", palette.tokyoAlpha, 0.04f..0.40f) { v ->
                onUpdatePalette { it.copy(tokyoAlpha = v) }
            }
            OpacitySliderRow("Gap Session Opacity", palette.gapAlpha, 0.04f..0.40f) { v ->
                onUpdatePalette { it.copy(gapAlpha = v) }
            }
            OpacitySliderRow("London Session Opacity", palette.londonAlpha, 0.04f..0.40f) { v ->
                onUpdatePalette { it.copy(londonAlpha = v) }
            }
            OpacitySliderRow("Grid Line Contrast", palette.gridAlpha, 0.03f..0.45f) { v ->
                onUpdatePalette { it.copy(enabled = true, gridAlpha = v) }
            }

            OutlinedButton(
                onClick = { onUpdatePalette { CustomThemePalette() } },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reset to Theme Default", color = lab.accentCyan)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatchRow(label: String, swatches: List<Long>, selectedHex: Long, onSelect: (Long) -> Unit) {
    val lab = LocalLabColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            swatches.forEach { hex ->
                val isSel = hex == selectedHex
                Box(
                    modifier = Modifier
                        .size(if (isSel) 34.dp else 28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}

@Composable
private fun OpacitySliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val lab = LocalLabColors.current
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
            Text("${(value * 100).toInt()}%", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
        }
        Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range)
    }
}

@Composable
fun OscillatorSubPanes(
    settings: IndicatorSettings,
    indicators: ComputedIndicators,
    candleCount: Int,
    rightBarFloat: Float,
    visibleBars: Float,
    priceAxisWidthPx: Float
) {
    val lab = LocalLabColors.current
    if (candleCount == 0) return

    if (settings.showRsi && indicators.rsi14.size >= candleCount) {
        OscillatorPane("RSI (14)", 0.0, 100.0, candleCount, rightBarFloat, visibleBars, priceAxisWidthPx) { plotW, plotH, firstVis, lastVis, xForIdx ->
            val y70 = (plotH * (1.0 - 0.70)).toFloat()
            val y30 = (plotH * (1.0 - 0.30)).toFloat()
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            drawLine(lab.bearish.copy(alpha = 0.45f), Offset(0f, y70), Offset(plotW, y70), 1f, pathEffect = dash)
            drawLine(lab.bullish.copy(alpha = 0.45f), Offset(0f, y30), Offset(plotW, y30), 1f, pathEffect = dash)
            val path = Path()
            val endIdx = min(lastVis, indicators.rsi14.lastIndex)
            for (i in firstVis..endIdx) {
                val x = xForIdx(i.toFloat())
                val y = (plotH * (1.0 - (indicators.rsi14[i] / 100.0).coerceIn(0.0, 1.0))).toFloat()
                if (i == firstVis) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = lab.tokyoPurple, style = Stroke(width = 1.8f))
            "%.1f".format(indicators.rsi14[endIdx.coerceIn(0, indicators.rsi14.lastIndex)])
        }
    }

    if (settings.showMacd && indicators.macdLine.size >= candleCount) {
        var maxAbs = 1.0
        val left = (rightBarFloat - visibleBars).toInt().coerceIn(0, candleCount - 1)
        val right = rightBarFloat.toInt().coerceIn(left, min(candleCount - 1, indicators.macdLine.lastIndex))
        for (i in left..right) {
            maxAbs = max(maxAbs, max(abs(indicators.macdLine[i]), max(abs(indicators.macdSignal[i]), abs(indicators.macdHist[i]))))
        }
        OscillatorPane("MACD (12,26,9)", -maxAbs, maxAbs, candleCount, rightBarFloat, visibleBars, priceAxisWidthPx) { plotW, plotH, firstVis, lastVis, xForIdx ->
            val yZero = plotH * 0.5f
            drawLine(lab.subtleBorder, Offset(0f, yZero), Offset(plotW, yZero), 1f)
            val barW = (plotW / visibleBars * 0.6f).coerceIn(1.5f, 10f)
            val pLine = Path()
            val pSig = Path()
            val endIdx = min(lastVis, indicators.macdLine.lastIndex)
            for (i in firstVis..endIdx) {
                val x = xForIdx(i.toFloat())
                val hVal = indicators.macdHist[i]
                val yH = (yZero - (hVal / maxAbs) * (plotH * 0.44f)).toFloat()
                val hCol = if (hVal >= 0) lab.bullish.copy(alpha = 0.45f) else lab.bearish.copy(alpha = 0.45f)
                drawRect(hCol, Offset(x - barW * 0.5f, min(yZero, yH)), Size(barW, abs(yH - yZero).coerceAtLeast(1f)))

                val yM = (yZero - (indicators.macdLine[i] / maxAbs) * (plotH * 0.44f)).toFloat()
                val yS = (yZero - (indicators.macdSignal[i] / maxAbs) * (plotH * 0.44f)).toFloat()
                if (i == firstVis) {
                    pLine.moveTo(x, yM); pSig.moveTo(x, yS)
                } else {
                    pLine.lineTo(x, yM); pSig.lineTo(x, yS)
                }
            }
            drawPath(pLine, color = lab.accentCyan, style = Stroke(width = 1.8f))
            drawPath(pSig, color = lab.warningAmber, style = Stroke(width = 1.4f))
            "%.1f".format(indicators.macdLine[endIdx.coerceIn(0, indicators.macdLine.lastIndex)])
        }
    }

    if (settings.showStochastic && indicators.stochK.size >= candleCount) {
        OscillatorPane("Stoch (14,3,3)", 0.0, 100.0, candleCount, rightBarFloat, visibleBars, priceAxisWidthPx) { plotW, plotH, firstVis, lastVis, xForIdx ->
            val y80 = (plotH * 0.20f)
            val y20 = (plotH * 0.80f)
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            drawLine(lab.bearish.copy(alpha = 0.45f), Offset(0f, y80), Offset(plotW, y80), 1f, pathEffect = dash)
            drawLine(lab.bullish.copy(alpha = 0.45f), Offset(0f, y20), Offset(plotW, y20), 1f, pathEffect = dash)
            val pK = Path()
            val pD = Path()
            val endIdx = min(lastVis, indicators.stochK.lastIndex)
            for (i in firstVis..endIdx) {
                val x = xForIdx(i.toFloat())
                val yk = (plotH * (1.0 - (indicators.stochK[i] / 100.0).coerceIn(0.0, 1.0))).toFloat()
                val yd = (plotH * (1.0 - (indicators.stochD[i] / 100.0).coerceIn(0.0, 1.0))).toFloat()
                if (i == firstVis) {
                    pK.moveTo(x, yk); pD.moveTo(x, yd)
                } else {
                    pK.lineTo(x, yk); pD.lineTo(x, yd)
                }
            }
            drawPath(pK, color = lab.accentCyan, style = Stroke(width = 1.8f))
            drawPath(pD, color = lab.warningAmber, style = Stroke(width = 1.4f))
            "%.1f".format(indicators.stochK[endIdx.coerceIn(0, indicators.stochK.lastIndex)])
        }
    }
}

@Composable
private fun OscillatorPane(
    title: String,
    minV: Double,
    maxV: Double,
    candleCount: Int,
    rightBarFloat: Float,
    visibleBars: Float,
    priceAxisWidthPx: Float,
    drawSeries: androidx.compose.ui.graphics.drawscope.DrawScope.(Float, Float, Int, Int, (Float) -> Float) -> String
) {
    val lab = LocalLabColors.current
    val labelPaint = remember(lab) {
        Paint().apply {
            isAntiAlias = true
            color = lab.textSecondary.toArgb()
            typeface = Typeface.MONOSPACE
        }
    }
    Column {
        HorizontalDivider(color = lab.subtleBorder)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(lab.chartBg)
        ) {
            if (candleCount <= 0) return@Canvas
            val plotW = (size.width - priceAxisWidthPx).coerceAtLeast(100f)
            val plotH = size.height
            val leftIdxF = rightBarFloat - visibleBars
            val firstVis = leftIdxF.toInt().coerceIn(0, candleCount - 1)
            val lastVis = rightBarFloat.toInt().coerceIn(firstVis, candleCount - 1)
            fun xForIdx(idx: Float): Float = ((idx - leftIdxF) / visibleBars) * plotW

            val curText = drawSeries(plotW, plotH, firstVis, lastVis, ::xForIdx)
            drawLine(lab.subtleBorder, Offset(plotW, 0f), Offset(plotW, plotH), 1f)
            labelPaint.textSize = 9.sp.toPx()
            drawContext.canvas.nativeCanvas.drawText("$title: $curText", 8.dp.toPx(), 12.dp.toPx(), labelPaint)
            drawContext.canvas.nativeCanvas.drawText("%.0f".format(maxV), plotW + 4.dp.toPx(), 12.dp.toPx(), labelPaint)
            drawContext.canvas.nativeCanvas.drawText("%.0f".format(minV), plotW + 4.dp.toPx(), plotH - 4.dp.toPx(), labelPaint)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReplayPaperTradingBar(
    replay: ReplayState,
    currentPrice: Double,
    onTogglePlay: () -> Unit,
    onStepForward: () -> Unit,
    onSetSpeed: (Int) -> Unit,
    onExitReplay: () -> Unit,
    onPlaceOrder: (String, PaperOrderType, Double?, Double, Double) -> Unit,
    onClosePosition: () -> Unit
) {
    val lab = LocalLabColors.current
    var riskUsd by remember { mutableDoubleStateOf(replay.defaultRiskUsd) }
    var rrRatio by remember { mutableDoubleStateOf(replay.defaultRr) }
    var orderType by remember { mutableStateOf(PaperOrderType.MARKET) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = lab.panelElevated.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onTogglePlay, modifier = Modifier.size(30.dp)) {
                        Icon(if (replay.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", tint = lab.accentCyan)
                    }
                    IconButton(onClick = onStepForward, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Step Forward", tint = lab.textPrimary)
                    }
                    listOf(1, 3, 10).forEach { sp ->
                        SelectablePill("${sp}x", replay.speedMultiplier == sp, onClick = { onSetSpeed(sp) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val eq = replay.totalEquity(currentPrice)
                    Text(
                        "Eq ${fmtUsd(eq)} (${replay.closedTrades.size}t)",
                        fontFamily = MonoFont,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (eq >= 0) lab.bullish else lab.bearish
                    )
                    Icon(Icons.Default.Close, contentDescription = "Exit Replay", tint = lab.bearish, modifier = Modifier.size(18.dp).clickable(onClick = onExitReplay))
                }
            }

            if (replay.openPosition != null) {
                val pos = replay.openPosition
                val unrl = pos.unrealizedPnl(currentPrice)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "OPEN ${pos.side} @ ${fmtPrice(pos.entryPrice)} (${"%.4f".format(pos.qtyBtc)} BTC)",
                            fontFamily = MonoFont,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pos.side == "BUY") lab.bullish else lab.bearish
                        )
                        Text(
                            "SL ${fmtPrice(pos.stopLoss)} • TP ${fmtPrice(pos.takeProfit)} • R:R 1:${"%.2f".format(pos.currentRr())} • Drag lines on chart",
                            fontFamily = MonoFont,
                            fontSize = 9.5.sp,
                            color = lab.textSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onClosePosition,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (unrl >= 0) lab.bullish else lab.bearish, contentColor = Color.White),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Close ${fmtUsd(unrl)}", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PaperOrderType.entries.forEach { ot ->
                        SelectablePill(ot.name, orderType == ot, onClick = { orderType = ot })
                    }
                    listOf(50.0, 100.0, 250.0).forEach { rk ->
                        SelectablePill("$${rk.toInt()}", riskUsd == rk, accentColor = lab.warningAmber, onClick = { riskUsd = rk })
                    }
                    listOf(1.5, 2.0, 3.0).forEach { rr ->
                        SelectablePill("${rr}R", rrRatio == rr, accentColor = lab.tokyoPurple, onClick = { rrRatio = rr })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val px = when (orderType) {
                                PaperOrderType.MARKET -> null
                                PaperOrderType.LIMIT -> currentPrice * 0.997
                                PaperOrderType.STOP -> currentPrice * 1.003
                            }
                            onPlaceOrder("BUY", orderType, px, riskUsd, rrRatio)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.bullish, contentColor = Color.Black),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text("${orderType.name} BUY", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val px = when (orderType) {
                                PaperOrderType.MARKET -> null
                                PaperOrderType.LIMIT -> currentPrice * 1.003
                                PaperOrderType.STOP -> currentPrice * 0.997
                            }
                            onPlaceOrder("SELL", orderType, px, riskUsd, rrRatio)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.bearish, contentColor = Color.White),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text("${orderType.name} SELL", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
