package com.example.data.network

import com.example.model.MarketIndex
import com.example.model.StockCandle
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class LiveChartResult(
    val yahooSymbol: String,
    val price: Double,
    val previousClose: Double,
    val dayHigh: Double,
    val dayLow: Double,
    val candles: List<StockCandle>
)

data class LiveMarketSnapshot(
    val usdToInr: Double,
    val nifty: MarketIndex?,
    val sensex: MarketIndex?,
    val stockQuotes: Map<String, LiveChartResult>,
    val fetchedAtMs: Long,
    val liveSymbolCount: Int
)

class IndianMarketService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLiveIndianMarket(yahooSymbols: List<String>): LiveMarketSnapshot =
        withContext(Dispatchers.IO) {
            val fxDeferred = async { fetchChart("INR=X") }
            val niftyDeferred = async { fetchChart("^NSEI") }
            val sensexDeferred = async { fetchChart("^BSESN") }

            val stockResults = coroutineScope {
                yahooSymbols.map { sym ->
                    async { sym to fetchChart(sym) }
                }.awaitAll()
            }

            val fxRate = fxDeferred.await()?.price?.takeIf { it in 60.0..120.0 } ?: 84.50
            val niftyRes = niftyDeferred.await()
            val sensexRes = sensexDeferred.await()

            val quoteMap = mutableMapOf<String, LiveChartResult>()
            stockResults.forEach { (sym, res) ->
                if (res != null && res.price > 0.0) {
                    quoteMap[sym] = res
                }
            }

            LiveMarketSnapshot(
                usdToInr = fxRate,
                nifty = niftyRes?.let {
                    MarketIndex(
                        symbol = "^NSEI",
                        name = "NIFTY 50",
                        value = it.price,
                        previousClose = it.previousClose,
                        isLive = true
                    )
                },
                sensex = sensexRes?.let {
                    MarketIndex(
                        symbol = "^BSESN",
                        name = "SENSEX",
                        value = it.price,
                        previousClose = it.previousClose,
                        isLive = true
                    )
                },
                stockQuotes = quoteMap,
                fetchedAtMs = System.currentTimeMillis(),
                liveSymbolCount = quoteMap.size
            )
        }

    private fun fetchChart(yahooSymbol: String): LiveChartResult? {
        return try {
            val encoded = URLEncoder.encode(yahooSymbol, "UTF-8")
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?interval=15m&range=1d"
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                parseYahooChart(yahooSymbol, body)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseYahooChart(yahooSymbol: String, jsonBody: String): LiveChartResult? {
        val root = JSONObject(jsonBody)
        val chart = root.optJSONObject("chart") ?: return null
        val resultArr = chart.optJSONArray("result") ?: return null
        if (resultArr.length() == 0) return null

        val first = resultArr.getJSONObject(0)
        val meta = first.optJSONObject("meta") ?: return null

        val regularPrice = meta.optDouble("regularMarketPrice", Double.NaN)
        if (regularPrice.isNaN() || regularPrice <= 0.0) return null

        val prevClose = meta.optDouble("chartPreviousClose", regularPrice)
            .let { if (it.isNaN() || it <= 0.0) regularPrice else it }
        val dayHigh = meta.optDouble("regularMarketDayHigh", regularPrice)
            .let { if (it.isNaN() || it <= 0.0) regularPrice else it }
        val dayLow = meta.optDouble("regularMarketDayLow", regularPrice)
            .let { if (it.isNaN() || it <= 0.0) regularPrice else it }

        val timestamps = first.optJSONArray("timestamp")
        val quoteObj = first.optJSONObject("indicators")
            ?.optJSONArray("quote")
            ?.optJSONObject(0)

        val candles = mutableListOf<StockCandle>()
        if (timestamps != null && quoteObj != null) {
            val opens = quoteObj.optJSONArray("open")
            val highs = quoteObj.optJSONArray("high")
            val lows = quoteObj.optJSONArray("low")
            val closes = quoteObj.optJSONArray("close")

            val count = timestamps.length()
            for (i in 0 until count) {
                val c = closes?.optDouble(i, Double.NaN) ?: Double.NaN
                if (c.isNaN() || c <= 0.0) continue
                val o = opens?.optDouble(i, c)?.let { if (it.isNaN() || it <= 0.0) c else it } ?: c
                val h = highs?.optDouble(i, maxOf(o, c))?.let { if (it.isNaN() || it <= 0.0) maxOf(o, c) else it } ?: maxOf(o, c)
                val l = lows?.optDouble(i, minOf(o, c))?.let { if (it.isNaN() || it <= 0.0) minOf(o, c) else it } ?: minOf(o, c)
                val ts = timestamps.optLong(i, System.currentTimeMillis() / 1000L) * 1000L
                candles.add(StockCandle(open = o, high = h, low = l, close = c, timestampMs = ts))
            }
        }

        val recentCandles = if (candles.size > 28) candles.takeLast(28) else candles
        return LiveChartResult(
            yahooSymbol = yahooSymbol,
            price = regularPrice,
            previousClose = prevClose,
            dayHigh = dayHigh,
            dayLow = dayLow,
            candles = recentCandles
        )
    }
}
