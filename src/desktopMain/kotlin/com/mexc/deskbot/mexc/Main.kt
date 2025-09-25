package com.mexc.deskbot.mexc

import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.* // Make sure you have the correct dependency for Material 3
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.foundation.layout.BoxWithConstraints

// Ensure all necessary imports for Candle, Signal, MexcClient, and indicators
import com.mexc.deskbot.mexc.api.MexcClient // API client for fetching market data
import com.mexc.deskbot.mexc.models.Candle // Model for Candles
import com.mexc.deskbot.mexc.models.Signal // Model for Signals
import com.mexc.deskbot.mexc.indicators.* // Import functions like sma, rsi, macd

/**
 * Two charts (A & B) responsive:
 * - Wide window: side-by-side, each square.
 * - Narrow window: stacked vertically.
 * Page remains vertically scrollable.
 */

private val allowedIntervals = listOf(
    "1m", "3m", "5m", "15m", "30m", "1h", "2h", "4h", "6h", "8h", "12h", "1d", "3d", "1w", "1M"
)

private val symbolOptions = listOf(
    "BTCUSDT", "ETHUSDT", "SOLUSDT", "XRPUSDT", "BNBUSDT",
    "ADAUSDT", "DOGEUSDT", "MATICUSDT", "LTCUSDT", "AVAXUSDT"
)

@Composable
fun App() {
    val scope = rememberCoroutineScope()
    val vScroll = rememberScrollState()
    val crosshairBus = remember { CrosshairBus() }

    // -------- Chart A controls --------
    var symbolA by remember { mutableStateOf("BTCUSDT") }
    var intervalA by remember { mutableStateOf("5m") }

    // -------- Chart B controls --------
    var symbolB by remember { mutableStateOf("ETHUSDT") }
    var intervalB by remember { mutableStateOf("5m") }

    // Auto refresh (applies to BOTH charts)
    var autoRefresh by remember { mutableStateOf(false) }
    var everySecText by remember { mutableStateOf("0.5") }
    val everySec = everySecText.toDoubleOrNull()?.coerceIn(0.2, 60.0) ?: 0.5

    // Indicator toggles + params (shared for both charts)
    var showSma by remember { mutableStateOf(true) }
    var smaPeriodText by remember { mutableStateOf("20") }
    val smaPeriod = smaPeriodText.toIntOrNull()?.coerceIn(2, 400) ?: 20

    var showRsi by remember { mutableStateOf(true) }
    var rsiPeriodText by remember { mutableStateOf("14") }
    val rsiPeriod = rsiPeriodText.toIntOrNull()?.coerceIn(2, 200) ?: 14

    var showMacd by remember { mutableStateOf(true) }
    var macdFastText by remember { mutableStateOf("12") }
    var macdSlowText by remember { mutableStateOf("26") }
    var macdSignalText by remember { mutableStateOf("9") }
    val macdFast = macdFastText.toIntOrNull()?.coerceIn(2, 200) ?: 12
    val macdSlow = macdSlowText.toIntOrNull()?.coerceIn(2, 400) ?: 26
    val macdSignal = macdSignalText.toIntOrNull()?.coerceIn(2, 200) ?: 9

    // -------- Chart A data --------
    var candlesA by remember { mutableStateOf<List<Candle>>(emptyList()) }
    var smaA by remember { mutableStateOf<List<Double>?>(null) }
    var rsiA by remember { mutableStateOf<List<Double>?>(null) }
    var macdHistA by remember { mutableStateOf<List<Double>?>(null) }
    var signalsA by remember { mutableStateOf<List<Signal>>(emptyList()) }
    var statusA by remember { mutableStateOf("Idle") }
    var analysisA by remember { mutableStateOf("") }
    var errorA by remember { mutableStateOf<String?>(null) }

    // -------- Chart B data --------
    var candlesB by remember { mutableStateOf<List<Candle>>(emptyList()) }
    var smaB by remember { mutableStateOf<List<Double>?>(null) }
    var rsiB by remember { mutableStateOf<List<Double>?>(null) }
    var macdHistB by remember { mutableStateOf<List<Double>?>(null) }
    var signalsB by remember { mutableStateOf<List<Signal>>(emptyList()) }
    var statusB by remember { mutableStateOf("Idle") }
    var analysisB by remember { mutableStateOf("") }
    var errorB by remember { mutableStateOf<String?>(null) }

    // -------- News Panel --------
    @Composable
    fun NewsPanel() {
        var newsList by remember { mutableStateOf<List<String>>(emptyList()) }

        // Placeholder for fetching news
        fun fetchNews() {
            // Example placeholder code:
            // newsList = fetchFromNewsAPI() // Replace with actual API call
        }

        // Call to fetch news on composition
        LaunchedEffect(Unit) {
            fetchNews()
        }

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("Market News", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface) // Changed h6 to titleMedium
            Spacer(modifier = Modifier.height(8.dp))
            newsList.forEach { headline ->
                Text(headline, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }

    // Keep your existing fetchOnce, runA, and runB functions unchanged...

    // Auto refresh both
    LaunchedEffect(autoRefresh, everySec, symbolA, intervalA, symbolB, intervalB) {
        if (!autoRefresh) return@LaunchedEffect
        while (isActive) {
            runA()
            runB()
            kotlinx.coroutines.delay((everySec * 1000).toLong())
        }
    }

    // Auto-run when user changes symbol/interval
    LaunchedEffect(symbolA, intervalA) { runA() }
    LaunchedEffect(symbolB, intervalB) { runB() }

    TradeBotTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val isNarrow = maxWidth < 1100.dp

                if (!isNarrow) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        Column(modifier = Modifier.weight(1f)) {
                            // Chart A component would go here
                        }
                        Spacer(modifier = Modifier.width(16.dp)) // Space between charts
                        Column(modifier = Modifier.weight(1f)) {
                            // Chart B component would go here
                        }
                        NewsPanel() // Add NewsPanel component to the right of charts
                    }
                } else {
                    Column {
                        Column(modifier = Modifier.weight(1f)) {
                            // Chart A component would go here
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            // Chart B component would go here
                        }
                        NewsPanel() // Add NewsPanel component at the bottom
                    }
                }
            }
        }
    }
}

/* ------------ Entry ------------ */

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "MEXC Desk Bot") {
        App()
    }
}