package com.thangkieu.purrlook.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.net.URLEncoder

/**
 * Yahoo Finance's public quote and search feeds. They need no key, but they aren't an
 * official API, so they can change. Prices are delayed (about 15 minutes for most markets).
 */
object Yahoo {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun chartUrl(symbol: String) =
        "https://query1.finance.yahoo.com/v8/finance/chart/${enc(symbol)}?range=1d&interval=5m"

    fun searchUrl(query: String) =
        "https://query2.finance.yahoo.com/v1/finance/search?q=${enc(query)}&quotesCount=8&newsCount=0"

    fun parseChart(body: String): Quote? {
        val root = json.parseToJsonElement(body)
        val result = root.obj("chart")?.arr("result")?.firstOrNull() as? JsonObject ?: return null
        val meta = result.obj("meta") ?: return null
        val symbol = meta.str("symbol") ?: return null
        val price = meta.num("regularMarketPrice") ?: return null
        val previous = meta.num("previousClose") ?: meta.num("chartPreviousClose")
        return Quote(
            symbol = symbol,
            name = meta.str("shortName") ?: meta.str("longName") ?: "",
            price = price,
            previousClose = previous,
            currency = meta.str("currency") ?: "",
            marketTime = (meta["regularMarketTime"] as? JsonPrimitive)?.longOrNull ?: 0,
            exchange = meta.str("fullExchangeName") ?: meta.str("exchangeName") ?: "",
            points = closes(result),
        )
    }

    /** The day's closing prices from the chart's 5-minute bars, gaps skipped, thinned to at most [max] points. */
    fun closes(result: JsonObject, max: Int = 120): List<Double> {
        val quote = result.obj("indicators")?.arr("quote")?.firstOrNull() as? JsonObject ?: return emptyList()
        val raw = quote.arr("close")?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull } ?: return emptyList()
        return Chart.thin(raw, max)
    }

    fun parseSearch(body: String): List<SearchHit> {
        val quotes = json.parseToJsonElement(body).arr("quotes") ?: return emptyList()
        return quotes.mapNotNull { q ->
            val o = q as? JsonObject ?: return@mapNotNull null
            val symbol = o.str("symbol") ?: return@mapNotNull null
            val type = o.str("quoteType") ?: ""
            if (type.isNotEmpty() && type !in setOf("EQUITY", "ETF", "MUTUALFUND", "INDEX")) return@mapNotNull null
            SearchHit(
                symbol = symbol,
                name = o.str("shortname") ?: o.str("longname") ?: "",
                exchange = o.str("exchDisp") ?: o.str("exchange") ?: "",
                type = type,
            )
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8")
}

internal fun JsonElement.obj(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject
internal fun JsonElement.arr(key: String): JsonArray? = (this as? JsonObject)?.get(key) as? JsonArray
internal fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
internal fun JsonObject.num(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
