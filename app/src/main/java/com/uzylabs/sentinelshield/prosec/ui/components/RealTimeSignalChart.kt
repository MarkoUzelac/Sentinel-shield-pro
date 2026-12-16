package com.uzylabs.sentinelshield.prosec.ui.components

import android.graphics.PathMeasure
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.drawscope.clipRect
import com.uzylabs.sentinelshield.prosec.model.EvidenceStatus
import com.uzylabs.sentinelshield.prosec.model.SignalTelemetrySample
import com.uzylabs.sentinelshield.prosec.ui.theme.JetBrainsMonoFontFamily
import com.uzylabs.sentinelshield.prosec.ui.theme.LocalReducedMotion
import com.uzylabs.sentinelshield.prosec.ui.theme.LocalSentinelPalette
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorAmber
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorBgPrimary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorBgSecondary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorBorder
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorCyan
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorPrimary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorRed
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorSurfaceElevated
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorTextPrimary
import com.uzylabs.sentinelshield.prosec.ui.theme.PhosphorTextSecondary
import com.uzylabs.sentinelshield.prosec.ui.theme.TextMuted
import kotlin.math.roundToInt

private enum class SignalSeriesFilter(val key: String, val label: String) {
    ALL("all", "ALL"),
    CELLULAR("cellular", "CELL"),
    WIFI("wifi", "WI-FI"),
    BLE("ble", "BLE")
}

/**
 * Native Jetpack Compose real-time multi-domain signal strength chart.
 * Visualizes live incoming Cellular (dBm), Wi-Fi (RSSI), and BLE peak advertisement (RSSI)
 * values with interactive scrubbing, dBm gridlines, warning threshold line, and live statistics.
 */
@Composable
fun RealTimeSignalChartCard(
    samples: List<SignalTelemetrySample>,
    isLiveActive: Boolean,
    modifier: Modifier = Modifier,
    warningThresholdDbm: Int = -105
) {
    var activeFilter by remember { mutableStateOf(SignalSeriesFilter.ALL) }
    var inspectedIndex by remember(samples.size) { mutableStateOf<Int?>(null) }

    val hasAnyRealData = remember(samples, activeFilter) {
        samples.any { sample ->
            when (activeFilter) {
                SignalSeriesFilter.ALL ->
                    sample.cellularDbm != null || sample.wifiRssi != null || sample.blePeakRssi != null
                SignalSeriesFilter.CELLULAR -> sample.cellularDbm != null
                SignalSeriesFilter.WIFI -> sample.wifiRssi != null
                SignalSeriesFilter.BLE -> sample.blePeakRssi != null
            }
        }
    }

    val primarySeriesValues = remember(samples, activeFilter) {
        samples.mapNotNull { sample ->
            when (activeFilter) {
                SignalSeriesFilter.ALL -> sample.cellularDbm ?: sample.wifiRssi ?: sample.blePeakRssi
                SignalSeriesFilter.CELLULAR -> sample.cellularDbm
                SignalSeriesFilter.WIFI -> sample.wifiRssi
                SignalSeriesFilter.BLE -> sample.blePeakRssi
            }
        }
    }

    val minValue = remember(samples, activeFilter, warningThresholdDbm) {
        val rawMin = samples.flatMap { sample ->
            buildList {
                if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.CELLULAR) {
                    sample.cellularDbm?.let { add(it) }
                }
                if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.WIFI) {
                    sample.wifiRssi?.let { add(it) }
                }
                if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.BLE) {
                    sample.blePeakRssi?.let { add(it) }
                }
            }
        }.minOrNull() ?: -115
        minOf(rawMin, warningThresholdDbm, -120).coerceAtLeast(-140)
    }

    val maxValue = remember(samples, activeFilter) {
        val rawMax = samples.flatMap { sample ->
            buildList {
                if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.CELLULAR) {
                    sample.cellularDbm?.let { add(it) }
                }
                if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.WIFI) {
                    sample.wifiRssi?.let { add(it) }
                }
                if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.BLE) {
                    sample.blePeakRssi?.let { add(it) }
                }
            }
        }.maxOrNull() ?: -45
        maxOf(rawMax, -45).coerceAtMost(-20)
    }

    val reducedMotion = LocalReducedMotion.current
    val livePulseAlpha = if (reducedMotion) {
        0.75f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "SignalLivePulse")
        val animatedAlpha by infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900),
                repeatMode = RepeatMode.Reverse
            ),
            label = "LiveDotAlpha"
        )
        animatedAlpha
    }

    val pathProgress = remember(activeFilter) { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(activeFilter, hasAnyRealData, reducedMotion) {
        if (!hasAnyRealData) {
            pathProgress.snapTo(if (reducedMotion) 1f else 0f)
        } else if (reducedMotion) {
            pathProgress.snapTo(1f)
        } else if (pathProgress.value < 1f) {
            pathProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
            )
        }
    }

    TacticalCard(
        title = "Signal Strength History",
        subtitle = "Cellular, Wi-Fi & BLE levels over time",
        icon = Icons.AutoMirrored.Filled.ShowChart,
        status = if (hasAnyRealData) EvidenceStatus.ACTIVE else EvidenceStatus.UNAVAILABLE,
        modifier = modifier.testTag("realtime_signal_chart_card"),
        action = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(PhosphorSurfaceElevated)
                    .border(0.6.dp, PhosphorBorder.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (isLiveActive) PhosphorPrimary.copy(alpha = livePulseAlpha)
                            else TextMuted
                        )
                )
                Text(
                    text = if (isLiveActive) "LIVE · ${samples.size}" else "${samples.size} OBS",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isLiveActive) PhosphorPrimary else PhosphorTextSecondary
                )
            }
        }
    ) {
        // Domain Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SignalSeriesFilter.entries.forEach { filter ->
                val accent = when (filter) {
                    SignalSeriesFilter.ALL -> PhosphorPrimary
                    SignalSeriesFilter.CELLULAR -> PhosphorPrimary
                    SignalSeriesFilter.WIFI -> PhosphorCyan
                    SignalSeriesFilter.BLE -> PhosphorAmber
                }
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = {
                        activeFilter = filter
                        inspectedIndex = null
                    },
                    label = {
                        Text(
                            text = filter.label,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.22f),
                        selectedLabelColor = accent
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("signal_chart_filter_${filter.key}")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (!hasAnyRealData) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PhosphorBgPrimary.copy(alpha = 0.72f))
                    .border(0.8.dp, PhosphorBorder.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                    .padding(16.dp)
                    .testTag("signal_chart_empty_state"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ShowChart,
                        contentDescription = "Signal chart awaiting telemetry",
                        tint = PhosphorCyan,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "NO REAL SIGNAL TELEMETRY OBSERVED YET",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = PhosphorTextPrimary
                    )
                    Text(
                        text = "Grant radio permissions or tap Start Live / Scan to plot real Cellular, Wi-Fi, or BLE dBm readings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        } else {
            val latestVal = primarySeriesValues.lastOrNull()
            val minStat = primarySeriesValues.minOrNull()
            val maxStat = primarySeriesValues.maxOrNull()
            val avgStat = if (primarySeriesValues.isNotEmpty()) {
                primarySeriesValues.average().roundToInt()
            } else null

            // Summary Stats Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PhosphorBgSecondary)
                    .border(0.8.dp, PhosphorBorder.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatChip("LATEST", latestVal?.let { "$it dBm" } ?: "N/A", PhosphorPrimary)
                StatChip("MIN", minStat?.let { "$it dBm" } ?: "--", PhosphorAmber)
                StatChip("AVG", avgStat?.let { "$it dBm" } ?: "--", PhosphorCyan)
                StatChip("MAX", maxStat?.let { "$it dBm" } ?: "--", PhosphorPrimary)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Interactive Canvas Chart with dBm axis labels
            val span = (maxValue - minValue).coerceAtLeast(10)
            val midDbm = minValue + (span / 2)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .width(42.dp)
                        .height(172.dp)
                        .padding(end = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "$maxValue",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        color = TextMuted
                    )
                    Text(
                        text = "$midDbm",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        color = TextMuted
                    )
                    Text(
                        text = "$minValue",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        color = TextMuted
                    )
                }

                val palette = LocalSentinelPalette.current
                val drawFraction = pathProgress.value.coerceIn(0f, 1f)
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(172.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PhosphorBgPrimary.copy(alpha = 0.85f))
                        .border(0.8.dp, PhosphorBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("signal_chart_canvas")
                        .semantics {
                            contentDescription = "Real-time signal strength chart showing ${samples.size} telemetry samples"
                        }
                        .pointerInput(samples.size) {
                            detectTapGestures { offset ->
                                if (samples.isEmpty() || size.width <= 0) return@detectTapGestures
                                val idx = if (samples.size == 1) 0 else {
                                    ((offset.x / size.width.toFloat()) * (samples.size - 1))
                                        .roundToInt()
                                        .coerceIn(0, samples.lastIndex)
                                }
                                inspectedIndex = idx
                            }
                        }
                        .pointerInput(samples.size) {
                            detectHorizontalDragGestures(
                                onDragEnd = {},
                                onHorizontalDrag = { change, _ ->
                                    if (samples.isEmpty() || size.width <= 0) return@detectHorizontalDragGestures
                                    val idx = if (samples.size == 1) 0 else {
                                        ((change.position.x / size.width.toFloat()) * (samples.size - 1))
                                            .roundToInt()
                                            .coerceIn(0, samples.lastIndex)
                                    }
                                    inspectedIndex = idx
                                }
                            )
                        }
                ) {
                    val gridFractions = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
                    gridFractions.forEach { frac ->
                        val y = frac * size.height
                        drawLine(
                            color = palette.border.copy(alpha = 0.45f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f
                        )
                    }

                    // Warning threshold line
                    if (warningThresholdDbm in minValue..maxValue) {
                        val warnNorm = (warningThresholdDbm - minValue).toFloat() / span.toFloat()
                        val warnY = size.height - (warnNorm * size.height)
                        drawLine(
                            color = PhosphorRed.copy(alpha = 0.68f),
                            start = Offset(0f, warnY),
                            end = Offset(size.width, warnY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    }

                    fun yFor(dbm: Int): Float {
                        val norm = ((dbm - minValue).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                        return size.height - (norm * size.height)
                    }

                    fun xFor(index: Int): Float {
                        return if (samples.size <= 1) size.width / 2f
                        else (index.toFloat() / (samples.size - 1).toFloat()) * size.width
                    }

                    fun drawSeries(
                        color: Color,
                        fillGradient: Boolean,
                        extractor: (SignalTelemetrySample) -> Int?
                    ) {
                        val strokePath = Path()
                        var activeSegment = false
                        val validPoints = mutableListOf<Offset>()
                        val areaPath = Path()
                        var segmentStartX = 0f
                        var prevX = 0f

                        samples.forEachIndexed { idx, sample ->
                            val value = extractor(sample)
                            if (value != null) {
                                val pt = Offset(xFor(idx), yFor(value))
                                validPoints += pt
                                if (!activeSegment) {
                                    strokePath.moveTo(pt.x, pt.y)
                                    if (fillGradient) {
                                        areaPath.moveTo(pt.x, size.height)
                                        areaPath.lineTo(pt.x, pt.y)
                                        segmentStartX = pt.x
                                    }
                                    activeSegment = true
                                } else {
                                    strokePath.lineTo(pt.x, pt.y)
                                    if (fillGradient) {
                                        areaPath.lineTo(pt.x, pt.y)
                                    }
                                }
                                prevX = pt.x
                            } else if (activeSegment) {
                                if (fillGradient) {
                                    areaPath.lineTo(prevX, size.height)
                                    areaPath.lineTo(segmentStartX, size.height)
                                    areaPath.close()
                                }
                                activeSegment = false
                            }
                        }

                        if (activeSegment && fillGradient && validPoints.size >= 2) {
                            areaPath.lineTo(prevX, size.height)
                            areaPath.lineTo(segmentStartX, size.height)
                            areaPath.close()
                            clipRect(right = size.width * drawFraction) {
                                drawPath(
                                    path = areaPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(color.copy(alpha = 0.24f), Color.Transparent),
                                        startY = 0f,
                                        endY = size.height
                                    )
                                )
                            }
                        }

                        if (validPoints.size >= 2) {
                            val progressiveComposePath = if (drawFraction >= 0.999f) {
                                strokePath
                            } else {
                                val androidFull = strokePath.asAndroidPath()
                                val measure = PathMeasure(androidFull, false)
                                val segmentOut = android.graphics.Path()
                                var remainingLength = measure.length * drawFraction
                                do {
                                    val segLen = measure.length
                                    if (segLen > 0f && remainingLength > 0f) {
                                        val stopD = remainingLength.coerceAtMost(segLen)
                                        measure.getSegment(0f, stopD, segmentOut, true)
                                        remainingLength -= segLen
                                    }
                                } while (remainingLength > 0f && measure.nextContour())
                                segmentOut.asComposePath()
                            }
                            drawPath(
                                path = progressiveComposePath,
                                color = color,
                                style = Stroke(
                                    width = 2.2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        validPoints.forEachIndexed { i, pt ->
                            val pointThreshold = if (validPoints.size <= 1) 0f else i.toFloat() / validPoints.lastIndex.toFloat()
                            if (drawFraction + 0.02f >= pointThreshold) {
                                val isLatest = i == validPoints.lastIndex
                                drawCircle(
                                    color = if (isLatest) Color.White else color,
                                    radius = if (isLatest) 3.6.dp.toPx() else 2.2.dp.toPx(),
                                    center = pt
                                )
                                if (isLatest) {
                                    drawCircle(
                                        color = color.copy(alpha = 0.35f),
                                        radius = 6.dp.toPx(),
                                        center = pt
                                    )
                                }
                            }
                        }
                    }

                    if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.BLE) {
                        drawSeries(PhosphorAmber, fillGradient = activeFilter == SignalSeriesFilter.BLE) { it.blePeakRssi }
                    }
                    if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.WIFI) {
                        drawSeries(palette.cyan, fillGradient = activeFilter == SignalSeriesFilter.WIFI) { it.wifiRssi }
                    }
                    if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.CELLULAR) {
                        drawSeries(palette.primary, fillGradient = true) { it.cellularDbm }
                    }

                    // Interactive scrub crosshair
                    val idx = inspectedIndex?.coerceIn(0, samples.lastIndex)
                    if (idx != null) {
                        val cursorX = xFor(idx)
                        drawLine(
                            color = palette.cyan.copy(alpha = 0.85f),
                            start = Offset(cursorX, 0f),
                            end = Offset(cursorX, size.height),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Legend + Timestamp Axis
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.CELLULAR) {
                        SeriesLegendDot("CELL", PhosphorPrimary)
                    }
                    if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.WIFI) {
                        SeriesLegendDot("WI-FI", PhosphorCyan)
                    }
                    if (activeFilter == SignalSeriesFilter.ALL || activeFilter == SignalSeriesFilter.BLE) {
                        SeriesLegendDot("BLE", PhosphorAmber)
                    }
                    SeriesLegendDot("WARN ${warningThresholdDbm}", PhosphorRed)
                }
                val startTime = samples.firstOrNull()?.capturedAt?.substringAfter("T")?.removeSuffix("Z") ?: "--"
                val endTime = samples.lastOrNull()?.capturedAt?.substringAfter("T")?.removeSuffix("Z") ?: "--"
                Text(
                    text = "$startTime → $endTime",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Inspected Sample Details (when user taps or drags across the chart)
            val inspectedSample = inspectedIndex?.let { samples.getOrNull(it) }
            if (inspectedSample != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PhosphorSurfaceElevated)
                        .border(0.8.dp, PhosphorCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("signal_chart_inspector_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${inspectedSample.capturedAt.substringAfter("T").removeSuffix("Z")} (${inspectedSample.technology})",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = PhosphorCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "CELL ${inspectedSample.cellularDbm ?: "--"} · WIFI ${inspectedSample.wifiRssi ?: "--"} · BLE ${inspectedSample.blePeakRssi ?: "--"} dBm",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = PhosphorTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 8.sp,
            color = TextMuted
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun SeriesLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            color = PhosphorTextSecondary
        )
    }
}
