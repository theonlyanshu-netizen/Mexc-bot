package com.mexc.deskbot.mexc

import kotlin.math.abs
import kotlin.math.max

fun sma(series: List<Double>, period: Int): List<Double> {
    if (period <= 0 || series.isEmpty()) return emptyList()
    val out = MutableList(series.size) { Double.NaN }
    var sum = 0.0
    for (i in series.indices) {
        sum += series[i]
        if (i >= period) sum -= series[i - period]
        if (i >= period - 1) out[i] = sum / period
    }
    return out
}

private fun ema(series: List<Double>, period: Int): List<Double> {
    if (period <= 0 || series.isEmpty()) return emptyList()
    val k = 2.0 / (period + 1.0)
    val out = MutableList(series.size) { Double.NaN }
    var prev = series[0]
    out[0] = prev
    for (i in 1 until series.size) {
        prev = series[i] * k + prev * (1 - k)
        out[i] = prev
    }
    return out
}

fun rsi(series: List<Double>, period: Int): List<Double> {
    if (series.size < period + 1 || period <= 0) return emptyList()
    val gains = MutableList(series.size) { 0.0 }
    val losses = MutableList(series.size) { 0.0 }
    for (i in 1 until series.size) {
        val chg = series[i] - series[i - 1]
        gains[i] = max(chg, 0.0)
        losses[i] = max(-chg, 0.0)
    }
    val avgGain = ema(gains, period)
    val avgLoss = ema(losses, period)
    val out = MutableList(series.size) { Double.NaN }
    for (i in series.indices) {
        val g = avgGain[i]
        val l = avgLoss[i]
        if (!g.isNaN() && !l.isNaN()) {
            out[i] = if (l == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + (g / l)))
        }
    }
    return out
}

data class MacdResult(
    val macd: List<Double>,
    val signal: List<Double>,
    val histogram: List<Double>
)

fun macd(series: List<Double>, fast: Int = 12, slow: Int = 26, signal: Int = 9): MacdResult {
    if (series.isEmpty()) return MacdResult(emptyList(), emptyList(), emptyList())
    val emaFast = ema(series, fast)
    val emaSlow = ema(series, slow)
    val line = MutableList(series.size) { Double.NaN }
    for (i in series.indices) {
        val a = emaFast[i]; val b = emaSlow[i]
        if (!a.isNaN() && !b.isNaN()) line[i] = a - b
    }
    val sig = ema(line.map { if (it.isNaN()) 0.0 else it }, signal)
    val hist = MutableList(series.size) { Double.NaN }
    for (i in series.indices) {
        val m = line[i]; val s = sig[i]
        if (!m.isNaN() && !s.isNaN()) hist[i] = m - s
    }
    return MacdResult(line, sig, hist)
}
