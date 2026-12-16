package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.Yahoo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YahooTest {
    private val chart = """
        {"chart":{"result":[{"meta":{"currency":"USD","symbol":"VUAA.L","exchangeName":"LSE",
        "fullExchangeName":"LSE","instrumentType":"ETF","regularMarketTime":1765896060,
        "regularMarketPrice":112.48,"chartPreviousClose":111.79,"previousClose":111.79,
        "longName":"Vanguard S&P 500 UCITS ETF","shortName":"VANGUARD S&P 500 UCITS ETF"},
        "timestamp":[1765872000],"indicators":{"quote":[{"close":[112.48]}]}}],"error":null}}
    """.trimIndent()

    @Test fun readsPriceAndChange() {
        val q = Yahoo.parseChart(chart)!!
        assertEquals("VUAA.L", q.symbol)
        assertEquals(112.48, q.price, 1e-9)
        assertEquals(111.79, q.previousClose!!, 1e-9)
        assertEquals("USD", q.currency)
        assertEquals(1765896060L, q.marketTime)
        assertEquals(0.617, q.changePercent!!, 0.001)
        assertEquals("VANGUARD S&P 500 UCITS ETF", q.name)
    }

    @Test fun fallsBackToChartPreviousClose() {
        val body = """{"chart":{"result":[{"meta":{"symbol":"FPT.VN","currency":"VND","regularMarketPrice":128500,"chartPreviousClose":128500}}]}}"""
        val q = Yahoo.parseChart(body)!!
        assertEquals(128500.0, q.previousClose!!, 0.0)
        assertEquals(0.0, q.changePercent!!, 0.0)
    }

    @Test fun unknownTickerGivesNothing() {
        val body = """{"chart":{"result":null,"error":{"code":"Not Found","description":"No data found, symbol may be delisted"}}}"""
        assertNull(Yahoo.parseChart(body))
    }

    @Test fun searchKeepsStocksAndFunds() {
        val body = """
            {"quotes":[
              {"exchange":"SES","shortname":"DBS Group Holdings Ltd","quoteType":"EQUITY","symbol":"D05.SI","exchDisp":"Singapore"},
              {"exchange":"CCC","shortname":"DBS","quoteType":"CRYPTOCURRENCY","symbol":"DBS-USD"},
              {"exchange":"PCX","longname":"Vanguard S&P 500 ETF","quoteType":"ETF","symbol":"VOO","exchDisp":"NYSEArca"}
            ],"news":[]}
        """.trimIndent()
        val hits = Yahoo.parseSearch(body)
        assertEquals(listOf("D05.SI", "VOO"), hits.map { it.symbol })
        assertEquals("Singapore", hits[0].exchange)
        assertEquals("Vanguard S&P 500 ETF", hits[1].name)
    }

    @Test fun readsTheDaysPricesForTheChart() {
        val body = """{"chart":{"result":[{"meta":{"symbol":"VOO","regularMarketPrice":3,"previousClose":2},
            "timestamp":[1,2,3,4],"indicators":{"quote":[{"close":[1.5,null,2.5,3]}]}}]}}"""
        assertEquals(listOf(1.5, 2.5, 3.0), Yahoo.parseChart(body)!!.points)
        assertEquals(listOf(112.48), Yahoo.parseChart(chart)!!.points)
    }

    @Test fun encodesSymbolsInUrls() {
        assertEquals(
            "https://query1.finance.yahoo.com/v8/finance/chart/%5EGSPC?range=1d&interval=5m",
            Yahoo.chartUrl("^GSPC"),
        )
    }
}
