package com.mexc.deskbot.mexc
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class SignalType { BUY, SELL }
data class Signal(val index: Int, val type: SignalType)

/**
 * Conservative, volatility-buffered breakouts:
 *  - Trend filter vs SMA (if provided)
 *  - Break recent range with ATR buffer
 *  - Momentum: MACD histogram must be on correct side of zero AND sloping that way (if provided)
 *  - RSI bias gate
 *  - Signals only at bar close (no repaint)
 */
object SignalEngine {

    // ---- Tunables (stricter per your request) ----
    private const val LOOKBACK_BARS = 20          // break a longer range
    private const val ATR_PERIOD = 14
    private const val ATR_BUFFER = 0.50           // stronger breakout
    private const val RSI_BUY_MIN = 55.0
    private const val RSI_SELL_MAX = 45.0

    fun computeSignals(
        candles: List<Candle>,
        sma: List<Double> = emptyList(),
        rsi: List<Double> = emptyList(),
        macdHistogram: List<Double> = emptyList()
    ): List<Signal> {
        val n = candles.size
        if (n < max(ATR_PERIOD + 2, LOOKBACK_BARS + 2)) return emptyList()

        val closes = candles.map { it.close }
        val atrVals = atr(candles, ATR_PERIOD)

        fun trendOk(i: Int, isBuy: Boolean): Boolean {
            val s = sma.getOrNull(i) ?: return true
            return if (isBuy) closes[i] >= s else closes[i] <= s
        }

        fun macdOk(i: Int, isBuy: Boolean): Boolean {
            if (macdHistogram.isEmpty() || i < 2) return true
            val a = macdHistogram[i - 2]
            val b = macdHistogram[i - 1]
            val c = macdHistogram[i]
            val slopeOk = if (isBuy) (c >= b && b >= a) else (c <= b && b <= a)
            val zeroSideOk = if (isBuy) (c > 0.0) else (c < 0.0)
            return slopeOk && zeroSideOk
        }

        fun rsiOk(i: Int, isBuy: Boolean): Boolean {
            val r = rsi.getOrNull(i) ?: return true
            return if (isBuy) r >= RSI_BUY_MIN else r <= RSI_SELL_MAX
        }

        fun highestHigh(i: Int, lookback: Int): Double {
            var hi = Double.NEGATIVE_INFINITY
            val start = (i - lookback).coerceAtLeast(0)
            for (k in start..i) hi = max(hi, candles[k].high)
            return hi
        }

        fun lowestLow(i: Int, lookback: Int): Double {
            var lo = Double.POSITIVE_INFINITY
            val start = (i - lookback).coerceAtLeast(0)
            for (k in start..i) lo = min(lo, candles[k].low)
            return lo
        }

        val out = ArrayList<Signal>()

        for (i in (LOOKBACK_BARS + 1) until n) {
            val close = closes[i]
            val atr = atrVals.getOrNull(i) ?: continue

            // BUY: break prior range high by ATR buffer
            val hh = highestHigh(i - 1, LOOKBACK_BARS)
            val buyBreak = close > (hh + atr * ATR_BUFFER)
            if (buyBreak && trendOk(i, true) && macdOk(i, true) && rsiOk(i, true)) {
                out += Signal(i, SignalType.BUY)
                continue
            }

            // SELL: break prior range low by ATR buffer
            val ll = lowestLow(i - 1, LOOKBACK_BARS)
            val sellBreak = close < (ll - atr * ATR_BUFFER)
            if (sellBreak && trendOk(i, false) && macdOk(i, false) && rsiOk(i, false)) {
                out += Signal(i, SignalType.SELL)
            }
        }
        return out
    }

    // Wilder ATR
    private fun atr(c: List<Candle>, period: Int): List<Double> {
        if (c.size < period + 1) return List(c.size) { Double.NaN }
        val tr = MutableList(c.size) { 0.0 }
        tr[0] = c[0].high - c[0].low
        for (i in 1 until c.size) {
            val high = c[i].high
            val low = c[i].low
            val pc = c[i - 1].close
            val a = high - low
            val b = abs(high - pc)
            val d = abs(low - pc)
            tr[i] = max(a, max(b, d))
        }
        val out = MutableList(c.size) { Double.NaN }
        var seed = 0.0
        for (i in 0 until period) seed += tr[i]
        seed /= period
        out[period - 1] = seed
        val alpha = 1.0 / period
        for (i in period until c.size) {
            out[i] = (out[i - 1] * (1 - alpha)) + (tr[i] * alpha)
        }
        return out
    }
}
