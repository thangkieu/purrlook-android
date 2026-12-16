package com.thangkieu.purrlook.data

import android.content.Context
import com.thangkieu.purrlook.core.Quote
import com.thangkieu.purrlook.core.SearchHit
import com.thangkieu.purrlook.core.Yahoo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

object Stocks {
    suspend fun search(query: String): List<SearchHit> =
        if (query.isBlank()) emptyList() else Yahoo.parseSearch(Http.get(Yahoo.searchUrl(query)))

    /** Fetches every ticker in every list (price and today's chart) and keeps the last good price of any that fail. */
    suspend fun refresh(context: Context) {
        val symbols = Store.get(context).symbols
        if (symbols.isEmpty()) return
        val results: List<Pair<String, Quote?>> = coroutineScope {
            symbols.map { s ->
                async {
                    s to try {
                        Yahoo.parseChart(Http.get(Yahoo.chartUrl(s)))
                    } catch (e: Exception) {
                        null
                    }
                }
            }.awaitAll()
        }
        val fresh = results.mapNotNull { (s, q) -> q?.let { s to it.copy(symbol = s) } }.toMap()
        val failed = results.filter { it.second == null }.map { it.first }
        Store.update(context) { st ->
            st.copy(
                quotes = st.quotes.filterKeys { it in st.symbols } + fresh,
                quotesUpdatedAt = if (fresh.isNotEmpty()) System.currentTimeMillis() else st.quotesUpdatedAt,
                stocksError = when {
                    failed.isEmpty() -> null
                    fresh.isEmpty() -> "Couldn't get prices. Check your connection."
                    else -> "No price for " + failed.joinToString(", ")
                },
            )
        }
    }
}
