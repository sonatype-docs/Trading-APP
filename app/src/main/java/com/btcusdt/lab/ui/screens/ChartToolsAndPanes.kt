package com.btcusdt.lab.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TouchApp
import com.btcusdt.lab.ui.components.LabEmptyState
import androidx.compose.material3.TextButton
import com.btcusdt.lab.engine.PaperClosedTrade
import kotlin.math.abs
import kotlin.math.max
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Technical Indicators & Chart Extras", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
            Text("TradingView-style chart overlays and stacked oscillator sub-panes", style = MaterialTheme.typography.labelSmall, color = lab.accentCyan)
            HorizontalDivider(color = lab.subtleBorder)

            Text("Main Chart Overlays", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan, fontWeight = FontWeight.SemiBold)
            IndicatorSwitchRow("Custom EMAs (${settings.customEmaLengths.joinToString("/")})", settings.showCustomEmas) {
                onUpdate { it.copy(showCustomEmas = !it.showCustomEmas) }
            }
            if (settings.showCustomEmas) {
                var newEmaText by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    settings.customEmaLengths.forEach { len ->
                        androidx.compose.material3.AssistChip(
                            onClick = {
                                onUpdate { s -> s.copy(customEmaLengths = s.customEmaLengths.filterNot { it == len }) }
                            },
                            label = { Text("EMA $len  ✕", fontSize = 11.sp, color = lab.textPrimary) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.OutlinedTextField(
                        value = newEmaText,
                        onValueChange = { newEmaText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Add EMA (e.g. 5, 9, 21)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.material3.Button(
                        onClick = {
                            val v = newEmaText.toIntOrNull()
                            if (v != null && v in 2..500) {
                                onUpdate { s -> s.copy(customEmaLengths = (s.customEmaLengths + v).distinct().sorted()) }
                                newEmaText = ""
                            }
                        }
                    ) { Text("Add", fontSize = 11.sp) }
                }
            }
            IndicatorSwitchRow("SMA (${settings.smaLength})", settings.showSma) { onUpdate { it.copy(showSma = !it.showSma) } }
            if (settings.showSma) {
                var smaTxt by androidx.compose.runtime.remember(settings.smaLength) { androidx.compose.runtime.mutableStateOf(settings.smaLength.toString()) }
                androidx.compose.material3.OutlinedTextField(
                    value = smaTxt,
                    onValueChange = {
                        smaTxt = it.filter { ch -> ch.isDigit() }
                        smaTxt.toIntOrNull()?.takeIf { v -> v in 2..500 }?.let { v -> onUpdate { s -> s.copy(smaLength = v) } }
                    },
                    label = { Text("SMA Length", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            IndicatorSwitchRow("VWAP (Daily UTC Anchored)", settings.showVwap) { onUpdate { it.copy(showVwap = !it.showVwap) } }
            IndicatorSwitchRow("Bollinger Bands (${settings.bbLength}, ${settings.bbMult})", settings.showBollinger) { onUpdate { it.copy(showBollinger = !it.showBollinger) } }
            if (settings.showBollinger) {
                var bbLenTxt by androidx.compose.runtime.remember(settings.bbLength) { androidx.compose.runtime.mutableStateOf(settings.bbLength.toString()) }
                var bbMultTxt by androidx.compose.runtime.remember(settings.bbMult) { androidx.compose.runtime.mutableStateOf(settings.bbMult.toString()) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedTextField(
                        value = bbLenTxt,
                        onValueChange = {
                            bbLenTxt = it.filter { ch -> ch.isDigit() }
                            bbLenTxt.toIntOrNull()?.takeIf { v -> v in 2..200 }?.let { v -> onUpdate { s -> s.copy(bbLength = v) } }
                        },
                        label = { Text("BB Length", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = bbMultTxt,
                        onValueChange = {
                            bbMultTxt = it
                            bbMultTxt.toDoubleOrNull()?.takeIf { v -> v in 0.5..5.0 }?.let { v -> onUpdate { s -> s.copy(bbMult = v) } }
                        },
                        label = { Text("BB StdDev", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            IndicatorSwitchRow("Supertrend (ATR ${settings.supertrendPeriod}, ${settings.supertrendMult})", settings.showSupertrend) { onUpdate { it.copy(showSupertrend = !it.showSupertrend) } }
            IndicatorSwitchRow("ATR Bands (14, 1.5x)", settings.showAtrBands) { onUpdate { it.copy(showAtrBands = !it.showAtrBands) } }

            HorizontalDivider(color = lab.subtleBorder)
            Text("Oscillator Sub-Panes", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan, fontWeight = FontWeight.SemiBold)
            IndicatorSwitchRow("RSI (${settings.rsiLength}) • 70/30 Levels", settings.showRsi) { onUpdate { it.copy(showRsi = !it.showRsi) } }
            if (settings.showRsi) {
                var rsiTxt by androidx.compose.runtime.remember(settings.rsiLength) { androidx.compose.runtime.mutableStateOf(settings.rsiLength.toString()) }
                androidx.compose.material3.OutlinedTextField(
                    value = rsiTxt,
                    onValueChange = {
                        rsiTxt = it.filter { ch -> ch.isDigit() }
                        rsiTxt.toIntOrNull()?.takeIf { v -> v in 2..100 }?.let { v -> onUpdate { s -> s.copy(rsiLength = v) } }
                    },
                    label = { Text("RSI Length", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            IndicatorSwitchRow("MACD (12, 26, 9) • Histogram", settings.showMacd) { onUpdate { it.copy(showMacd = !it.showMacd) } }
            IndicatorSwitchRow("Stochastic (14, 3, 3) • %K / %D", settings.showStochastic) { onUpdate { it.copy(showStochastic = !it.showStochastic) } }

            HorizontalDivider(color = lab.subtleBorder)
            Text("Events & Live Push Alerts", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan, fontWeight = FontWeight.SemiBold)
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
            .padding(vertical = 4.dp),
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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

@Composable
fun ReplayTopHudBar(
    replay: ReplayState,
    currentPrice: Double,
    onMoveBe: () -> Unit,
    onCloseHalf: () -> Unit,
    onClosePosition: () -> Unit,
    onReversePosition: () -> Unit
) {
    val lab = LocalLabColors.current
    val net = replay.netPnl(currentPrice)
    val eq = replay.totalEquity(currentPrice)
    val pos = replay.openPosition
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = lab.panelElevated.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "NET ${if (net >= 0) "+" else ""}${fmtUsd(net)}",
                    fontFamily = MonoFont,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (net >= 0) lab.bullish else lab.bearish
                )
                Text(
                    "Eq ${fmtUsd(eq)} · W/L ${replay.winCount}/${replay.lossCount} (${"%.1f".format(replay.winRatePct)}%)",
                    fontFamily = MonoFont,
                    fontSize = 11.sp,
                    color = lab.textSecondary
                )
            }
            if (pos != null) {
                val unrl = pos.unrealizedPnl(currentPrice, replay.feeRate)
                val unrlR = pos.unrealizedR(currentPrice)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${pos.side} ${"%.4f".format(pos.qtyBtc)} · ${if (unrlR >= 0) "+" else ""}${"%.2f".format(unrlR)}R (${if (unrl >= 0) "+" else ""}${fmtUsd(unrl)})",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (unrl >= 0) lab.bullish else lab.bearish,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SelectablePill("BE", pos.beMoved, accentColor = lab.warningAmber, onClick = onMoveBe)
                        SelectablePill("50%", false, accentColor = lab.accentCyan, onClick = onCloseHalf)
                        SelectablePill("Close", false, accentColor = lab.bearish, onClick = onClosePosition)
                        SelectablePill("Rev", false, accentColor = lab.tokyoPurple, onClick = onReversePosition)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReplayPaperTradingBar(
    replay: ReplayState,
    currentPrice: Double,
    tapToPlaceActive: Boolean,
    onToggleTapToPlace: () -> Unit,
    onTogglePlay: () -> Unit,
    onStepBack: () -> Unit,
    onStepForward: () -> Unit,
    onJumpNextDay: () -> Unit,
    onEditTargetTime: () -> Unit,
    onSetSpeed: (Int) -> Unit,
    onSetRisk: (Double) -> Unit,
    onSetRr: (Double) -> Unit,
    onExitReplay: () -> Unit,
    onPlaceOrder: (String, PaperOrderType, Double?, Double, Double) -> Unit,
    onConfirmDraftOrder: () -> Unit = {},
    onDiscardDraftOrder: () -> Unit = {},
    onCancelAllOrders: () -> Unit = {},
    onPlaceP05Bc: () -> Unit,
    onToggleFibTool: () -> Unit = {},
    fibActive: Boolean = false,
    onOpenLedger: () -> Unit
) {
    val lab = LocalLabColors.current
    var riskUsd by remember(replay.defaultRiskUsd) { mutableDoubleStateOf(replay.defaultRiskUsd) }
    var rrRatio by remember(replay.defaultRr) { mutableDoubleStateOf(replay.defaultRr) }
    var orderType by remember { mutableStateOf(PaperOrderType.LIMIT) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showOrderTypeMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = lab.panelElevated.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Row 1: Playback, Compact Speed Dropdown, Locked Time & Next Day
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onStepBack, enabled = replay.historyStack.isNotEmpty(), modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Step Back", tint = if (replay.historyStack.isNotEmpty()) lab.textPrimary else lab.textMuted)
                }
                IconButton(onClick = onTogglePlay, modifier = Modifier.size(28.dp)) {
                    Icon(if (replay.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", tint = lab.accentCyan)
                }
                IconButton(onClick = onStepForward, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Step Forward", tint = lab.textPrimary)
                }
                Box {
                    SelectablePill("${replay.speedMultiplier}x ▾", true, accentColor = lab.accentCyan, onClick = { showSpeedMenu = true })
                    DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }, containerColor = lab.panelBg) {
                        listOf(1, 2, 5, 10, 20).forEach { sp ->
                            DropdownMenuItem(
                                text = { Text("${sp}x", fontFamily = MonoFont, color = if (replay.speedMultiplier == sp) lab.accentCyan else lab.textPrimary) },
                                onClick = { showSpeedMenu = false; onSetSpeed(sp) }
                            )
                        }
                    }
                }
                SelectablePill(
                    "${"%02d:%02d".format(replay.targetHourIst, replay.targetMinIst)} IST",
                    true,
                    accentColor = lab.warningAmber,
                    onClick = onEditTargetTime
                )
                SelectablePill("Next Day", false, accentColor = lab.londonCyan, onClick = onJumpNextDay)
                IconButton(onClick = onExitReplay, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Exit Replay", tint = lab.bearish, modifier = Modifier.size(18.dp))
                }
            }

            // Row 2: Order Type Dropdown, Fib, Risk/R:R
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    SelectablePill("${orderType.name} ▾", !tapToPlaceActive, accentColor = lab.accentCyan, onClick = { showOrderTypeMenu = true })
                    DropdownMenu(expanded = showOrderTypeMenu, onDismissRequest = { showOrderTypeMenu = false }, containerColor = lab.panelBg) {
                        PaperOrderType.entries.forEach { ot ->
                            DropdownMenuItem(
                                text = { Text(ot.name, fontFamily = MonoFont, color = if (orderType == ot) lab.accentCyan else lab.textPrimary) },
                                onClick = { showOrderTypeMenu = false; orderType = ot }
                            )
                        }
                    }
                }
                SelectablePill("Fib", fibActive, accentColor = Color(0xFFF23645), onClick = onToggleFibTool)
                SelectablePill("Tap Place", tapToPlaceActive, accentColor = lab.warningAmber, onClick = onToggleTapToPlace)
                listOf(10.0, 25.0, 50.0, 100.0).forEach { rk ->
                    SelectablePill("$${rk.toInt()}", abs(riskUsd - rk) < 0.01, accentColor = lab.warningAmber, onClick = {
                        riskUsd = rk
                        onSetRisk(rk)
                    })
                }
                listOf(1.0, 1.5, 2.0, 3.0).forEach { rr ->
                    SelectablePill("${rr}R", abs(rrRatio - rr) < 0.01, accentColor = lab.tokyoPurple, onClick = {
                        rrRatio = rr
                        onSetRr(rr)
                    })
                }
            }

            // Row 3: Draft Confirm OR Buy/Sell + Cancel Orders + Ledger
            if (replay.draftOrder != null) {
                val d = replay.draftOrder
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = onConfirmDraftOrder,
                        colors = ButtonDefaults.buttonColors(containerColor = lab.bullish, contentColor = Color.Black),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text("✓ Confirm ${d.type.name} ${d.side} (${"%.4f".format(d.qtyBtc)})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onDiscardDraftOrder,
                        border = BorderStroke(1.dp, lab.bearish),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Discard", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bearish)
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { onPlaceOrder("BUY", orderType, null, riskUsd, rrRatio) },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.bullish, contentColor = Color.Black),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(32.dp)
                    ) {
                        Text("Buy ${orderType.name.lowercase().replaceFirstChar { it.uppercase() }}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Button(
                        onClick = { onPlaceOrder("SELL", orderType, null, riskUsd, rrRatio) },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.bearish, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(32.dp)
                    ) {
                        Text("Sell ${orderType.name.lowercase().replaceFirstChar { it.uppercase() }}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    if (replay.pendingOrders.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onCancelAllOrders,
                            border = BorderStroke(1.dp, lab.bearish.copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("Cancel (${replay.pendingOrders.size})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bearish, maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onPlaceP05Bc,
                            border = BorderStroke(1.dp, lab.londonCyan.copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("P05 B&C", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.londonCyan, maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenLedger,
                        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Trades (${replay.closedTrades.size})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ReplayLedgerSheet(
    replay: ReplayState,
    currentPrice: Double,
    onDismiss: () -> Unit,
    onCancelPendingOrder: (String) -> Unit,
    onSelectTradeTime: (Long) -> Unit,
    onRevealDate: () -> Unit = {}
) {
    val lab = LocalLabColors.current
    val trades = replay.closedTrades
    val net = replay.realizedPnl
    val grossWin = trades.filter { it.pnlUsd > 0.0 }.sumOf { it.pnlUsd }
    val grossLoss = abs(trades.filter { it.pnlUsd < 0.0 }.sumOf { it.pnlUsd })
    val pf = if (grossLoss > 0.0) grossWin / grossLoss else if (grossWin > 0.0) 99.9 else 0.0
    val avgR = if (trades.isEmpty()) 0.0 else trades.sumOf { it.rMultiple } / trades.size
    var eq = 0.0
    var peak = 0.0
    var maxDd = 0.0
    val eqCurve = mutableListOf(0.0)
    for (t in trades) {
        eq += t.pnlUsd
        eqCurve.add(eq)
        if (eq > peak) peak = eq
        maxDd = max(maxDd, peak - eq)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = lab.panelBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Replay Paper Ledger (${trades.size} Trades)", style = MaterialTheme.typography.titleMedium, color = lab.accentCyan)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (replay.blindMode) {
                        OutlinedButton(onClick = onRevealDate, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("Reveal Date", fontSize = 11.sp, color = lab.warningAmber)
                        }
                    }
                    Text(
                        "Net ${if (net >= 0) "+" else ""}${fmtUsd(net)}",
                        fontFamily = MonoFont,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (net >= 0) lab.bullish else lab.bearish
                    )
                }
            }

            if (eqCurve.size >= 2) {
                Canvas(modifier = Modifier.fillMaxWidth().height(54.dp).background(lab.panelElevated, RoundedCornerShape(8.dp))) {
                    val minV = eqCurve.minOrNull() ?: 0.0
                    val maxV = eqCurve.maxOrNull() ?: 1.0
                    val span = (maxV - minV).coerceAtLeast(1.0)
                    val dx = size.width / (eqCurve.size - 1).coerceAtLeast(1)
                    for (i in 1 until eqCurve.size) {
                        val x1 = (i - 1) * dx
                        val x2 = i * dx
                        val y1 = size.height - (((eqCurve[i - 1] - minV) / span) * (size.height - 10f)).toFloat() - 5f
                        val y2 = size.height - (((eqCurve[i] - minV) / span) * (size.height - 10f)).toFloat() - 5f
                        drawLine(
                            color = if (eqCurve.last() >= 0) lab.bullish else lab.bearish,
                            start = androidx.compose.ui.geometry.Offset(x1, y1),
                            end = androidx.compose.ui.geometry.Offset(x2, y2),
                            strokeWidth = 2.5f
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(8.dp), color = lab.panelElevated, modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(8.dp)) {
                        Text("Win Rate", fontSize = 11.sp, color = lab.textSecondary)
                        Text("${"%.1f".format(replay.winRatePct)}%", fontFamily = MonoFont, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                    }
                }
                Surface(shape = RoundedCornerShape(8.dp), color = lab.panelElevated, modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(8.dp)) {
                        Text("Profit Factor", fontSize = 11.sp, color = lab.textSecondary)
                        Text("${"%.2f".format(pf)}", fontFamily = MonoFont, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                    }
                }
                Surface(shape = RoundedCornerShape(8.dp), color = lab.panelElevated, modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(8.dp)) {
                        Text("Avg R / Max DD", fontSize = 11.sp, color = lab.textSecondary)
                        Text("${"%+.2f".format(avgR)}R / ${fmtUsd(maxDd)}", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                    }
                }
            }

            if (replay.pendingOrders.isNotEmpty()) {
                Text("Pending Orders (${replay.pendingOrders.size})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.warningAmber)
                replay.pendingOrders.forEach { ord ->
                    Surface(shape = RoundedCornerShape(8.dp), color = lab.panelElevated, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${ord.label} ${ord.type.name} ${ord.side} @ ${fmtPrice(ord.entryPrice)} · SL ${fmtPrice(ord.stopLoss)} · TP ${fmtPrice(ord.takeProfit)}",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onCancelPendingOrder(ord.id) }) {
                                Text("Cancel", fontSize = 11.sp, color = lab.bearish)
                            }
                        }
                    }
                }
            }

            if (trades.isEmpty()) {
                LabEmptyState(
                    icon = Icons.Default.TableChart,
                    title = "No closed replay trades yet",
                    guidance = "Place Market, Limit/Stop, or P05 B&C orders and step forward."
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(trades.reversed()) { t ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = lab.panelElevated,
                            modifier = Modifier.fillMaxWidth().clickable { onSelectTradeTime(t.entryTimeMs) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${t.label} ${t.side} · ${t.reason} · ${"%+.2f".format(t.rMultiple)}R",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (t.pnlUsd >= 0) lab.bullish else lab.bearish
                                    )
                                    Text(
                                        "${fmtPrice(t.entryPrice)} → ${fmtPrice(t.exitPrice)} · MFE ${fmtUsd(t.mfeUsd)} / MAE ${fmtUsd(t.maeUsd)}",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = lab.textSecondary
                                    )
                                }
                                Text(
                                    "${if (t.pnlUsd >= 0) "+" else ""}${fmtUsd(t.pnlUsd)}",
                                    fontFamily = MonoFont,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (t.pnlUsd >= 0) lab.bullish else lab.bearish
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StartReplaySheet(
    initialHourIst: Int,
    initialMinIst: Int,
    defaultStartMs: Long,
    onDismiss: () -> Unit,
    onStartReplay: (Long, Int, Int, Boolean, String) -> Unit
) {
    val lab = LocalLabColors.current
    val ctx = LocalContext.current
    val istZone = remember { ZoneId.of("Asia/Kolkata") }
    var targetHour by remember { mutableStateOf(initialHourIst.coerceIn(0, 23)) }
    var targetMin by remember { mutableStateOf(initialMinIst.coerceIn(0, 59)) }
    var blindMode by remember { mutableStateOf(false) }
    var blindDisplayMode by remember { mutableStateOf("INDEX") }
    var selectedDate by remember {
        mutableStateOf(Instant.ofEpochMilli(defaultStartMs).atZone(istZone).toLocalDate())
    }
    val dateFmt = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd (EEE)") }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = lab.panelBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Start Bar-by-Bar Replay", style = MaterialTheme.typography.titleMedium, color = lab.accentCyan)
            Text(
                "Pick the date & daily IST candle time to start from. Your candle time stays locked for Next Day jumps.",
                style = MaterialTheme.typography.bodySmall,
                color = lab.textSecondary
            )

            Surface(shape = RoundedCornerShape(10.dp), color = lab.panelElevated, border = BorderStroke(1.dp, lab.subtleBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Start Date", fontSize = 11.sp, color = lab.textSecondary)
                            Text(selectedDate.format(dateFmt), fontFamily = MonoFont, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                        }
                        OutlinedButton(onClick = {
                            DatePickerDialog(
                                ctx,
                                { _, y, m, d -> selectedDate = java.time.LocalDate.of(y, m + 1, d) },
                                selectedDate.year,
                                selectedDate.monthValue - 1,
                                selectedDate.dayOfMonth
                            ).show()
                        }) {
                            Text("Calendar", fontSize = 13.sp, color = lab.accentCyan)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val todayIst = ZonedDateTime.now(istZone).toLocalDate()
                        listOf(
                            "-3D" to todayIst.minusDays(3),
                            "-1W" to todayIst.minusWeeks(1),
                            "-1M" to todayIst.minusMonths(1),
                            "-6M" to todayIst.minusMonths(6),
                            "-1Y" to todayIst.minusYears(1),
                            "2025-01-02" to java.time.LocalDate.of(2025, 1, 2)
                        ).forEach { (lbl, dt) ->
                            SelectablePill(lbl, selectedDate == dt, accentColor = lab.accentCyan, onClick = { selectedDate = dt })
                        }
                    }
                }
            }

            Surface(shape = RoundedCornerShape(10.dp), color = lab.panelElevated, border = BorderStroke(1.dp, lab.subtleBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Locked Daily Candle Time (IST)", fontSize = 11.sp, color = lab.textSecondary)
                            Text(
                                "${"%02d:%02d".format(targetHour, targetMin)} IST",
                                fontFamily = MonoFont,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = lab.warningAmber
                            )
                        }
                        OutlinedButton(onClick = {
                            TimePickerDialog(
                                ctx,
                                { _, h, m -> targetHour = h; targetMin = m },
                                targetHour,
                                targetMin,
                                true
                            ).show()
                        }) {
                            Text("Pick Time", fontSize = 13.sp, color = lab.warningAmber)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { targetHour = (targetHour + 23) % 24 }, modifier = Modifier.weight(1f)) {
                            Text("-1 Hr", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { targetHour = (targetHour + 1) % 24 }, modifier = Modifier.weight(1f)) {
                            Text("+1 Hr", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { targetMin = (targetMin + 59) % 60 }, modifier = Modifier.weight(1f)) {
                            Text("-1 Min", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { targetMin = (targetMin + 1) % 60 }, modifier = Modifier.weight(1f)) {
                            Text("+1 Min", fontSize = 11.sp)
                        }
                    }
                }
            }

            Surface(shape = RoundedCornerShape(10.dp), color = lab.panelElevated, border = BorderStroke(1.dp, lab.subtleBorder), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Blind Replay Mode", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                            Text("Hides calendar dates & normalizes price to prevent hindsight bias", fontSize = 11.sp, color = lab.textSecondary)
                        }
                        androidx.compose.material3.Switch(checked = blindMode, onCheckedChange = { blindMode = it })
                    }
                    if (blindMode) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectablePill("Index (100.00)", blindDisplayMode == "INDEX", accentColor = lab.accentCyan, onClick = { blindDisplayMode = "INDEX" })
                            SelectablePill("Percent (%)", blindDisplayMode == "PERCENT", accentColor = lab.accentCyan, onClick = { blindDisplayMode = "PERCENT" })
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val minDate = java.time.LocalDate.of(2022, 1, 3)
                        val maxDate = ZonedDateTime.now(istZone).toLocalDate().minusDays(7)
                        val span = java.time.temporal.ChronoUnit.DAYS.between(minDate, maxDate).coerceAtLeast(1L)
                        var randDate = minDate.plusDays((0..span).random())
                        while (randDate.dayOfWeek == java.time.DayOfWeek.SATURDAY || randDate.dayOfWeek == java.time.DayOfWeek.SUNDAY) {
                            randDate = randDate.plusDays(1)
                        }
                        val startMs = ZonedDateTime.of(randDate.year, randDate.monthValue, randDate.dayOfMonth, targetHour, targetMin, 0, 0, istZone)
                            .toInstant()
                            .toEpochMilli()
                        onStartReplay(startMs, targetHour, targetMin, true, blindDisplayMode)
                    },
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Text("🎲 Random Blind", fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = lab.warningAmber)
                }
                Button(
                    onClick = {
                        val startMs = ZonedDateTime.of(selectedDate.year, selectedDate.monthValue, selectedDate.dayOfMonth, targetHour, targetMin, 0, 0, istZone)
                            .toInstant()
                            .toEpochMilli()
                        onStartReplay(startMs, targetHour, targetMin, blindMode, blindDisplayMode)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black),
                    modifier = Modifier.weight(1.3f).height(42.dp)
                ) {
                    Text(
                        if (blindMode) "Start Blind Replay" else "Start Replay",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
fun EditReplayTargetTimeDialog(
    currentHour: Int,
    currentMin: Int,
    onDismiss: () -> Unit,
    onSave: (Int, Int) -> Unit
) {
    val lab = LocalLabColors.current
    val ctx = LocalContext.current
    var h by remember { mutableStateOf(currentHour) }
    var m by remember { mutableStateOf(currentMin) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = lab.panelBg,
        title = { Text("Custom Daily Candle Time (IST)", color = lab.warningAmber, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${"%02d:%02d".format(h, m)} IST", fontFamily = MonoFont, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                    OutlinedButton(onClick = {
                        TimePickerDialog(ctx, { _, nh, nm -> h = nh; m = nm }, h, m, true).show()
                    }) {
                        Text("Pick Time", fontSize = 13.sp, color = lab.warningAmber)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { h = (h + 23) % 24 }, modifier = Modifier.weight(1f)) { Text("-1h", fontSize = 11.sp) }
                    OutlinedButton(onClick = { h = (h + 1) % 24 }, modifier = Modifier.weight(1f)) { Text("+1h", fontSize = 11.sp) }
                    OutlinedButton(onClick = { m = (m + 59) % 60 }, modifier = Modifier.weight(1f)) { Text("-1m", fontSize = 11.sp) }
                    OutlinedButton(onClick = { m = (m + 1) % 60 }, modifier = Modifier.weight(1f)) { Text("+1m", fontSize = 11.sp) }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(h, m) }, colors = ButtonDefaults.buttonColors(containerColor = lab.warningAmber, contentColor = Color.Black)) {
                Text("Save & Lock", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = lab.textSecondary) }
        }
    )
}
