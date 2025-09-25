@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.mexc.deskbot.mexc

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class CrosshairBus {
    var active by mutableStateOf(false)
    var timestampMs by mutableStateOf<Long?>(null)
    var yFraction by mutableStateOf(0.5f)
}

@Composable
fun CandleChart(
    candles: List<Candle>,
    sma20: List<Double>? = null,
    rsi14: List<Double>? = null,
    macdHistogram: List<Double>? = null,
    signals: List<Signal> = emptyList(),
    crosshair: CrosshairBus? = null
) {
    val bg = Color(0xFF15171B)
    val up = Color(0xFF3DDC84)
    val down = Color(0xFFE24C4C)
    val smaColor = Color(0xFF7DA7FF)
    val macdColor = Color(0xFFFFAA33)
    val buyColor = Color(0xFF22C55E)
    val sellColor = Color(0xFFEF4444)
    val crosshairColor = Color.White.copy(alpha = 0.45f)
    val gridColor = Color.White.copy(alpha = 0.08f)
    val labelBg = Color(0xFF1E293B).copy(alpha = 0.85f)
    val labelText = Color.White
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()) }

    // -------- Viewport --------
    var candlesPerScreen by remember { mutableStateOf(120f) }
    var xOffsetRight by remember { mutableStateOf(0f) }   // candles from right edge
    var priceScale by remember { mutableStateOf(1f) }
    var priceCenterShift by remember { mutableStateOf(0.0) }

    var lastVisibleCount by remember { mutableStateOf(120) }
    var lastLeftIndex by remember { mutableStateOf(0) }
    var mainSize by remember { mutableStateOf(IntSize(1, 1)) }

    // ---- Kinetic pan state (simple exponential decay) ----
    var timeVel by remember { mutableStateOf(0f) }     // candles/frame (approx)
    var priceVel by remember { mutableStateOf(0.0) }   // price-shift units/frame

    // For a tiny tooltip on click
    var selectedSignal by remember { mutableStateOf<Signal?>(null) }

    fun resetView() {
        candlesPerScreen = 120f
        xOffsetRight = 0f
        priceScale = 1f
        priceCenterShift = 0.0
        timeVel = 0f
        priceVel = 0.0
    }

    // -------- KINETIC ANIMATION LOOP --------
    LaunchedEffect(candles.size, mainSize) {
        // lightweight frame loop ~60fps
        val dtMs = 16L
        val timeFriction = 0.90f
        val priceFriction = 0.90
        val minVelX = 0.001f
        val minVelY = 1e-5

        while (isActive) {
            // Apply velocities
            if (abs(timeVel) > minVelX || kotlin.math.abs(priceVel) > minVelY) {
                // Boundaries for time pan
                val maxRight = max(0f, (candles.size - 1).toFloat())
                xOffsetRight = (xOffsetRight + timeVel).coerceIn(0f, maxRight)

                // Price pan: we don't know absolute bounds; allow free but decay
                priceCenterShift += priceVel

                // Friction
                timeVel *= timeFriction
                priceVel *= priceFriction

                // Stop when tiny
                if (abs(timeVel) <= minVelX) timeVel = 0f
                if (kotlin.math.abs(priceVel) <= minVelY) priceVel = 0.0
            }

            delay(dtMs)
        }
    }

    val density = LocalDensity.current

    Column(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(bg)
    ) {
        val mainWeight = 0.75f
        val macdWeight = 0.25f

        // ---------- MAIN PANEL ----------
        Box(
            Modifier
                .fillMaxWidth()
                .weight(mainWeight)
                .onSizeChanged { mainSize = it }
                // Trackpad scroll: horizontal = time pan (reversed), vertical = price pan
                .onPointerEvent(PointerEventType.Scroll) { evt ->
                    if (candles.isEmpty()) return@onPointerEvent
                    val change = evt.changes.firstOrNull() ?: return@onPointerEvent
                    val dx = change.scrollDelta.x   // two-finger horizontal
                    val dy = change.scrollDelta.y   // two-finger vertical

                    val w = mainSize.width.toFloat()
                    val padX = 6f
                    val candleW = max(2f, (w - padX * 2) / lastVisibleCount.coerceAtLeast(1))

                    // TIME PAN ←→  (use horizontal, REVERSED for natural feel)
                    val candlesDelta = (-dx) / candleW
                    xOffsetRight = (xOffsetRight + candlesDelta)
                        .coerceIn(0f, max(0f, candles.size - 1f))

                    // Add kinetic velocity for time
                    // scale so that a large swipe continues a bit
                    timeVel += candlesDelta * 0.35f

                    // PRICE PAN ↕ (swipe up moves view up)
                    val pxToPrice = 0.0025
                    val dPrice = -dy * pxToPrice * priceScale
                    priceCenterShift += dPrice

                    // Add kinetic velocity for price
                    priceVel += dPrice * 0.35
                }
                .pointerInput(candles) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        if (candles.isEmpty()) return@detectTransformGestures

                        val w = mainSize.width.toFloat()
                        val padX = 6f
                        val candleW = max(2f, (w - padX * 2) / lastVisibleCount.coerceAtLeast(1))

                        // Pinch zoom (anchored under centroid)
                        if (zoom != 1f) {
                            val oldCps = candlesPerScreen
                            val newCps = (oldCps / zoom).coerceIn(8f, 600f)

                            val anchorLocal =
                                ((centroid.x - padX) / candleW).coerceIn(0f, (lastVisibleCount - 1).toFloat())
                            val anchorIndex = lastLeftIndex + anchorLocal

                            candlesPerScreen = newCps

                            val newVisible = newCps
                            val newLeftIndexF = anchorIndex - anchorLocal * (newVisible / lastVisibleCount)
                            val newRightIndexF = (candles.size - 1).toFloat()
                            val desiredRightOffset =
                                (newRightIndexF - (newLeftIndexF + newVisible - 1f))
                            xOffsetRight = desiredRightOffset.coerceIn(0f, max(0f, candles.size - 1f))

                            priceScale = (priceScale * zoom).coerceIn(0.5f, 12f)
                            // zoom interaction should kill kinetic motion
                            timeVel = 0f; priceVel = 0.0
                        }

                        // Press-drag pan (match scroll directions) + momentum
                        if (pan != Offset.Zero) {
                            val candlesDelta = (-pan.x) / candleW   // REVERSED
                            xOffsetRight = (xOffsetRight + candlesDelta)
                                .coerceIn(0f, max(0f, candles.size - 1f))

                            val pxToPrice = 0.0025
                            val dPrice = -pan.y * pxToPrice * priceScale
                            priceCenterShift += dPrice

                            // Update kinetic velocities (dragging)
                            timeVel = candlesDelta * 0.50f
                            priceVel = dPrice * 0.50
                        }
                    }
                }
                .onPointerEvent(PointerEventType.Move) { evt ->
                    val bus = crosshair ?: return@onPointerEvent
                    if (candles.isEmpty()) return@onPointerEvent
                    val pos = evt.changes.firstOrNull()?.position ?: return@onPointerEvent

                    val w = mainSize.width.toFloat()
                    val h = mainSize.height.toFloat()
                    val padX = 6f
                    val candleW =
                        max(2f, (w - padX * 2) / lastVisibleCount.coerceAtLeast(1))
                    val local = ((pos.x - padX) / candleW).toInt()
                    val idx = (lastLeftIndex + local).coerceIn(0, candles.lastIndex)

                    bus.timestampMs = candles.getOrNull(idx)?.openTimeMs
                    if (h > 0f) bus.yFraction = (pos.y / h).coerceIn(0f, 1f)
                    bus.active = true
                }
                .pointerInput(Unit) {
                    var lastClick = 0L
                    detectTapGestures(
                        onTap = { pos ->
                            val now = System.currentTimeMillis()
                            if (now - lastClick < 300) {
                                resetView()
                                selectedSignal = null
                            } else {
                                // hit-test triangles roughly by x proximity
                                selectedSignal = null
                                val w = mainSize.width.toFloat()
                                val padX = 6f
                                val cps = max(8f, min(candlesPerScreen, candles.size.toFloat()))
                                val rightIndexF = (candles.size - 1).toFloat() - xOffsetRight
                                val rightIndex = rightIndexF.roundToInt().coerceIn(0, candles.lastIndex)
                                val leftIndex = (rightIndex - cps + 1f).roundToInt().coerceAtLeast(0)
                                val visibleCount = (rightIndex - leftIndex + 1).coerceAtLeast(1)
                                val candleW =
                                    max(2f, (w - padX * 2) / visibleCount)

                                signals.forEach { s ->
                                    val i = s.index
                                    if (i !in leftIndex..rightIndex) return@forEach
                                    val xCenter = padX + (i - leftIndex) * candleW + candleW / 2f
                                    if (abs(pos.x - xCenter) < 20f) {
                                        selectedSignal = s
                                    }
                                }
                            }
                            lastClick = now
                            // stop fling on tap
                            timeVel = 0f; priceVel = 0.0
                        }
                    )
                }
        ) {
            // Draw layer (grid, candles, SMA, triangles, crosshair lines)
            Canvas(
                Modifier
                    .fillMaxSize()
                    .zIndex(0f)
            ) {
                if (candles.isEmpty()) return@Canvas

                val w = size.width
                val h = size.height
                val padX = 6f
                val padY = 6f

                val cps = max(8f, min(candlesPerScreen, candles.size.toFloat()))
                val rightIndexF = (candles.size - 1).toFloat() - xOffsetRight
                val rightIndex = rightIndexF.roundToInt().coerceIn(0, candles.lastIndex)
                val leftIndex = (rightIndex - cps + 1f).roundToInt().coerceAtLeast(0)
                val visibleCount = (rightIndex - leftIndex + 1).coerceAtLeast(1)
                lastVisibleCount = visibleCount
                lastLeftIndex = leftIndex

                val candleW = max(2f, (w - padX * 2) / visibleCount)

                var minPrice = Double.POSITIVE_INFINITY
                var maxPrice = Double.NEGATIVE_INFINITY
                for (i in leftIndex..rightIndex) {
                    minPrice = min(minPrice, candles[i].low)
                    maxPrice = max(maxPrice, candles[i].high)
                }
                val baseRange = (maxPrice - minPrice).takeIf { it > 0 } ?: 1.0
                val mid = (minPrice + maxPrice) / 2.0 + priceCenterShift
                val half = (baseRange / 2.0) / priceScale.toDouble()
                val visMin = mid - half
                val visMax = mid + half
                val priceRange = (visMax - visMin).takeIf { it > 0 } ?: 1.0

                fun xForIndex(i: Int): Float = padX + (i - leftIndex) * candleW + candleW / 2f
                fun yForPrice(p: Double): Float {
                    val norm = (p - visMin) / priceRange
                    return (h - padY) - (norm * (h - padY * 2)).toFloat()
                }

                // Grid (horizontal)
                val gridSteps = 5
                for (g in 0..gridSteps) {
                    val y = padY + (h - padY * 2) * g / gridSteps
                    drawLine(gridColor, Offset(padX, y), Offset(w - padX, y))
                }
                // Grid (vertical)
                val step = (visibleCount / 6).coerceAtLeast(1)
                for (i in leftIndex..rightIndex step step) {
                    val x = xForIndex(i)
                    drawLine(gridColor, Offset(x, padY), Offset(x, h - padY))
                }

                // Candles
                for (i in leftIndex..rightIndex) {
                    val c = candles[i]
                    val xCenter = xForIndex(i)
                    val yOpen = yForPrice(c.open)
                    val yClose = yForPrice(c.close)
                    val yHigh = yForPrice(c.high)
                    val yLow = yForPrice(c.low)
                    val bodyColor = if (c.close >= c.open) up else down
                    drawLine(bodyColor, Offset(xCenter, yHigh), Offset(xCenter, yLow), 1.2f)
                    val left = xCenter - candleW * 0.4f
                    val right = xCenter + candleW * 0.4f
                    val top = min(yOpen, yClose)
                    val bottom = max(yOpen, yClose)
                    drawRect(bodyColor, Offset(left, top), Size(right - left, max(1f, bottom - top)))
                }

                // SMA
                if (!sma20.isNullOrEmpty()) {
                    val p = Path()
                    var started = false
                    for (i in leftIndex..rightIndex) {
                        val v = sma20.getOrNull(i) ?: continue
                        val x = xForIndex(i)
                        val y = yForPrice(v)
                        if (!started) { p.moveTo(x, y); started = true } else { p.lineTo(x, y) }
                    }
                    drawPath(p, smaColor, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
                }

                // Signals (triangles)
                if (signals.isNotEmpty()) {
                    val triW = (candleW * 1.6f).coerceIn(8f, 28f)
                    val triH = triW
                    signals.forEach { s ->
                        val i = s.index
                        if (i < leftIndex || i > rightIndex) return@forEach
                        val x = xForIndex(i)
                        if (s.type == SignalType.BUY) {
                            val y = yForPrice(candles[i].low) + triH * 1.4f
                            val path = Path().apply {
                                moveTo(x, y - triH / 2f)
                                lineTo(x - triW / 2f, y + triH / 2f)
                                lineTo(x + triW / 2f, y + triH / 2f)
                                close()
                            }
                            drawPath(path, Color.Black.copy(alpha = 0.55f))
                            drawPath(path, buyColor)
                        } else {
                            val y = yForPrice(candles[i].high) - triH * 1.4f
                            val path = Path().apply {
                                moveTo(x, y + triH / 2f)
                                lineTo(x - triW / 2f, y - triH / 2f)
                                lineTo(x + triW / 2f, y - triH / 2f)
                                close()
                            }
                            drawPath(path, Color.Black.copy(alpha = 0.55f))
                            drawPath(path, sellColor)
                        }
                    }
                }

                // Crosshair lines (shared)
                crosshair?.let { bus ->
                    if (bus.active) {
                        val ts = bus.timestampMs
                        if (ts != null) {
                            var bestIdx = -1
                            var bestDiff = Long.MAX_VALUE
                            for (i in candles.indices) {
                                val d = abs(candles[i].openTimeMs - ts)
                                if (d < bestDiff) { bestDiff = d; bestIdx = i }
                            }
                            if (bestIdx >= 0) {
                                val x = xForIndex(bestIdx)
                                drawLine(crosshairColor, Offset(x, 0f), Offset(x, h), 1.0f)
                            }
                        }
                        val y = (bus.yFraction.coerceIn(0f, 1f) * h)
                        drawLine(crosshairColor, Offset(0f, y), Offset(size.width, y), 1.0f)
                    }
                }
            }

            // Overlay labels: price axis, time axis, crosshair labels, tooltips, MINI STATS BOX
            LabelsOverlay(
                candles = candles,
                signals = signals,
                selectedSignal = selectedSignal,
                onDismissSignal = { selectedSignal = null },
                mainSize = mainSize,
                candlesPerScreen = candlesPerScreen,
                xOffsetRight = xOffsetRight,
                priceScale = priceScale,
                priceCenterShift = priceCenterShift,
                lastLeftIndex = lastLeftIndex,
                lastVisibleCount = lastVisibleCount,
                crosshair = crosshair,
                colors = OverlayColors(
                    labelBg = labelBg,
                    labelText = labelText,
                    buy = buyColor,
                    sell = sellColor
                ),
                timeFmt = timeFmt,
                smaValue = sma20?.lastOrNull(),
                rsiValue = rsi14?.lastOrNull()
            )
        }

        // ---------- MACD PANEL ----------
        Box(Modifier.fillMaxWidth().weight(macdWeight)) {
            Canvas(Modifier.fillMaxSize()) {
                val vals = macdHistogram
                if (vals.isNullOrEmpty() || candles.isEmpty()) return@Canvas

                val padX = 6f
                val padY = 6f
                val w = size.width
                val h = size.height

                val cps = max(8f, min(candlesPerScreen, candles.size.toFloat()))
                val rightIndexF = (candles.size - 1).toFloat() - xOffsetRight
                val rightIndex = rightIndexF.roundToInt().coerceIn(0, candles.lastIndex)
                val leftIndex = (rightIndex - cps + 1f).roundToInt().coerceAtLeast(0)
                val visibleCount = (rightIndex - leftIndex + 1).coerceAtLeast(1)

                val barW = max(2f, (w - padX * 2) / visibleCount)

                var maxAbs = 0.0
                for (i in leftIndex..rightIndex) {
                    val v = vals.getOrNull(i) ?: continue
                    maxAbs = max(maxAbs, abs(v))
                }
                if (maxAbs == 0.0) maxAbs = 1.0

                fun yForValue(v: Double): Float {
                    val mid = h / 2f
                    val norm = (v / maxAbs).toFloat()
                    return mid - norm * (h / 2f - padY)
                }

                val baseY = h / 2f
                for (i in leftIndex..rightIndex) {
                    val v = vals.getOrNull(i) ?: continue
                    val xCenter = padX + (i - leftIndex) * barW + barW / 2f
                    val left = xCenter - barW * 0.45f
                    val right = xCenter + barW * 0.45f
                    val y = yForValue(v)
                    val top = min(y, baseY)
                    val bottom = max(y, baseY)
                    drawRect(macdColor, Offset(left, top), Size(right - left, max(1f, bottom - top)))
                }
                drawLine(macdColor.copy(alpha = 0.35f), Offset(0f, baseY), Offset(size.width, baseY), 1f)
            }
        }
    }
}

private data class OverlayColors(
    val labelBg: Color,
    val labelText: Color,
    val buy: Color,
    val sell: Color
)

@Composable
private fun LabelsOverlay(
    candles: List<Candle>,
    signals: List<Signal>,
    selectedSignal: Signal?,
    onDismissSignal: () -> Unit,
    mainSize: IntSize,
    candlesPerScreen: Float,
    xOffsetRight: Float,
    priceScale: Float,
    priceCenterShift: Double,
    lastLeftIndex: Int,
    lastVisibleCount: Int,
    crosshair: CrosshairBus?,
    colors: OverlayColors,
    timeFmt: DateTimeFormatter,
    smaValue: Double?,
    rsiValue: Double?
) {
    if (candles.isEmpty() || mainSize.width <= 1 || mainSize.height <= 1) return

    val padX = 6f
    val padY = 6f
    val w = mainSize.width.toFloat()
    val h = mainSize.height.toFloat()

    val cps = max(8f, min(candlesPerScreen, candles.size.toFloat()))
    val rightIndexF = (candles.size - 1).toFloat() - xOffsetRight
    val rightIndex = rightIndexF.roundToInt().coerceIn(0, candles.lastIndex)
    val leftIndex = (rightIndex - cps + 1f).roundToInt().coerceAtLeast(0)
    val visibleCount = (rightIndex - leftIndex + 1).coerceAtLeast(1)

    val candleW = max(2f, (w - padX * 2) / visibleCount)

    var minPrice = Double.POSITIVE_INFINITY
    var maxPrice = Double.NEGATIVE_INFINITY
    for (i in leftIndex..rightIndex) {
        minPrice = min(minPrice, candles[i].low)
        maxPrice = max(maxPrice, candles[i].high)
    }
    val baseRange = (maxPrice - minPrice).takeIf { it > 0 } ?: 1.0
    val mid = (minPrice + maxPrice) / 2.0 + priceCenterShift
    val half = (baseRange / 2.0) / priceScale.toDouble()
    val visMin = mid - half
    val visMax = mid + half
    val priceRange = (visMax - visMin).takeIf { it > 0 } ?: 1.0

    fun xForIndex(i: Int): Float = padX + (i - leftIndex) * candleW + candleW / 2f
    fun yForPrice(p: Double): Float {
        val norm = (p - visMin) / priceRange
        return (h - padY) - (norm * (h - padY * 2)).toFloat()
    }
    fun priceAtY(y: Float): Double {
        val norm = ((h - padY) - y) / (h - padY * 2)
        return visMin + (priceRange * norm.coerceIn(0f, 1f))
    }

    val gridSteps = 5
    val priceLines = (0..gridSteps).map { g ->
        val y = padY + (h - padY * 2) * g / gridSteps
        val price = visMax - (priceRange * g / gridSteps)
        Pair(y, price)
    }

    val timeStep = (visibleCount / 6).coerceAtLeast(1)
    val timeTicks = (leftIndex..rightIndex step timeStep).map { i ->
        val x = xForIndex(i)
        val ts = candles[i].openTimeMs
        Pair(x, ts)
    }

    Box(Modifier.fillMaxSize().zIndex(1f)) {

        // --- Mini stats box (top-left): SMA & RSI ---
        MiniStatsBox(
            sma = smaValue,
            rsi = rsiValue,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 8.dp, top = 8.dp),
            bg = colors.labelBg,
            fg = colors.labelText
        )

        // Price axis labels (right side)
        priceLines.forEach { (yPx, price) ->
            LabelBox(
                text = fmt5(price),
                bg = colors.labelBg,
                fg = colors.labelText,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset {
                        val y = yPx.toInt() - 12
                        androidx.compose.ui.unit.IntOffset((w - 80f).toInt(), y)
                    }
                    .width(72.dp)
            )
        }

        // Time axis labels (bottom)
        timeTicks.forEach { (xPx, tsMs) ->
            LabelBox(
                text = timeFmt.format(Instant.ofEpochMilli(tsMs)),
                bg = colors.labelBg,
                fg = colors.labelText,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset {
                        val x = (xPx - 28f).toInt().coerceIn(0, (w - 56f).toInt())
                        androidx.compose.ui.unit.IntOffset(x, 2)
                    }
                    .width(56.dp)
            )
        }

        // Crosshair labels
        crosshair?.let { bus ->
            if (bus.active) {
                val ts = bus.timestampMs
                if (ts != null) {
                    var bestIdx = -1
                    var bestDiff = Long.MAX_VALUE
                    for (i in candles.indices) {
                        val d = abs(candles[i].openTimeMs - ts)
                        if (d < bestDiff) { bestDiff = d; bestIdx = i }
                    }
                    if (bestIdx >= 0) {
                        val x = xForIndex(bestIdx)
                        LabelBox(
                            text = timeFmt.format(Instant.ofEpochMilli(candles[bestIdx].openTimeMs)),
                            bg = colors.labelBg,
                            fg = colors.labelText,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .offset { androidx.compose.ui.unit.IntOffset((x - 28f).toInt().coerceIn(0, (w - 56f).toInt()), 2) }
                                .width(56.dp)
                        )
                    }
                }
                val y = (bus.yFraction.coerceIn(0f, 1f) * h)
                LabelBox(
                    text = fmt5(priceAtY(y)),
                    bg = colors.labelBg,
                    fg = colors.labelText,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset { androidx.compose.ui.unit.IntOffset((w - 80f).toInt(), (y - 12f).toInt()) }
                        .width(72.dp)
                )
            }
        }

        // Signal tooltip
        selectedSignal?.let { s ->
            val i = s.index
            if (i in candles.indices) {
                val x = xForIndex(i)
                val y = if (s.type == SignalType.BUY) yForPrice(candles[i].low) else yForPrice(candles[i].high)
                val text = "${s.type} @ ${fmt5(candles[i].close)}"
                val bg = if (s.type == SignalType.BUY) colors.buy.copy(alpha = 0.85f) else colors.sell.copy(alpha = 0.85f)
                LabelBox(
                    text = text,
                    bg = bg,
                    fg = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            val bx = (x - 60f).toInt().coerceIn(0, (w - 120f).toInt())
                            val by = (y - 34f).toInt().coerceAtLeast(0)
                            androidx.compose.ui.unit.IntOffset(bx, by)
                        }
                        .width(120.dp)
                )
            }
        }
    }
}

@Composable
private fun LabelBox(
    text: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        androidx.compose.material3.Text(
            text = text,
            color = fg,
            style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
            maxLines = 1
        )
    }
}

@Composable
private fun MiniStatsBox(
    sma: Double?,
    rsi: Double?,
    modifier: Modifier = Modifier,
    bg: Color,
    fg: Color
) {
    val smaText = sma?.let { "SMA20 ${fmt5(it)}" }
    val rsiText = rsi?.let { "RSI14 ${fmt5(it)}" }
    if (smaText == null && rsiText == null) return

    val text = listOfNotNull(smaText, rsiText).joinToString("   •   ")
    LabelBox(
        text = text,
        bg = bg,
        fg = fg,
        modifier = modifier
    )
}

/** Compact numeric formatting to ~5 digits total, with smart decimals. */
private fun fmt5(v: Double): String {
    val a = kotlin.math.abs(v)
    return when {
        a >= 10000 -> "%,.0f".format(v)      // 12345
        a >= 1000  -> "%,.1f".format(v)      // 1234.5
        a >= 100   -> "%,.2f".format(v)      // 123.45
        a >= 10    -> "%.3f".format(v)       // 12.345
        a >= 1     -> "%.4f".format(v)       // 1.2345
        else       -> "%.5f".format(v)       // 0.12345
    }
}
