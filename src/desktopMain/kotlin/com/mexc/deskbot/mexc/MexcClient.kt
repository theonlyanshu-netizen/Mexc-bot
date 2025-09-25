package com.mexc.deskbot.mexc

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.headers
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.*

object MexcClient {
    private const val BASE = "https://api.mexc.com"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = HttpClient(CIO) {
        install(ContentNegotiation) { json(json) }
        expectSuccess = true
    }

    suspend fun getKlines(symbol: String, interval: String, limit: Int = 300): List<Candle> {
        val resp: String = client.get("$BASE/api/v3/klines") {
            parameter("symbol", symbol)
            parameter("interval", interval)
            parameter("limit", limit)
            headers {
                append(HttpHeaders.Accept, "application/json")
                append(HttpHeaders.UserAgent, "MexDeskBot/1.0 (ComposeDesktop)")
            }
        }.body()

        val root = json.parseToJsonElement(resp).jsonArray
        return root.map { el ->
            val arr = el.jsonArray
            Candle(
                openTimeMs = arr[0].jsonPrimitive.long,
                open = arr[1].jsonPrimitive.double,
                high = arr[2].jsonPrimitive.double,
                low = arr[3].jsonPrimitive.double,
                close = arr[4].jsonPrimitive.double,
                volume = arr[5].jsonPrimitive.double,
                closeTimeMs = arr[6].jsonPrimitive.long
            )
        }
    }
}
