package com.mexc.deskbot.mexc

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO

object MexcSignedClient {
    // Stub: you can wire HMAC/keys later; kept so project compiles.
    private val client = HttpClient(CIO)

    suspend fun getAccount(): String = """{"ok":true,"note":"stub"}"""
    suspend fun getOpenOrders(symbol: String): String = "[]"
}
