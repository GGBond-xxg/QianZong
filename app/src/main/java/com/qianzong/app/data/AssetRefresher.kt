package com.qianzong.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

interface AssetQuotes {
    suspend fun fx(from: String, to: String): Quote
    suspend fun freshFx(from:String,to:String):Quote=fx(from,to)
    suspend fun price(category: String, symbol: String, currency: String, unit: String): Quote
}

data class AssetRefreshFailure(val name: String, val reason: String)
data class AssetRefreshResult(val updated: Int = 0, val skipped: Int = 0, val failures: List<AssetRefreshFailure> = emptyList())

/** One explicit refresh. Only complete price + FX snapshots are committed per holding. */
class AssetRefresher(private val quotes: AssetQuotes) {
    suspend fun refresh(
        assets: List<Asset>,
        base: String,
        commit: suspend (original: Asset, updated: Asset) -> Boolean
    ): AssetRefreshResult = coroutineScope {
        // Build one shared job per quote before starting any work. A slow symbol must
        // not hold up unrelated holdings, and duplicate holdings share failures too.
        val permits=Semaphore(4)
        val commitLock=Mutex()
        fun request(block:suspend ()->Quote):Deferred<Result<Quote>> = async(start=CoroutineStart.LAZY) {
            try {Result.success(permits.withPermit {block().fresh()})}
            catch(e:CancellationException) {throw e}
            catch(e:Exception) {Result.failure(e)}
        }
        fun market(asset:Asset)=asset.kind==AssetKind.INVESTMENT && asset.quantity.isNotBlank() && asset.category!="其他资产"
        fun key(asset:Asset)=listOf(asset.category,asset.symbol.trim().uppercase(),asset.currency,asset.metalUnit)
        val eligible=assets.filterNot {asset->
            (asset.kind==AssetKind.INVESTMENT && asset.amount==0L &&
                (asset.quantity.isBlank() || runCatching {NativeCore.parse(asset.quantity,8)==0L}.getOrDefault(false))) ||
                (!market(asset) && asset.currency==base)
        }
        val rates=eligible.filter {it.currency!=base && (!market(it) || it.symbol.isNotBlank())}.map {it.currency}.distinct()
            .associateWith {currency->request {quotes.fx(currency,base)}}
        val prices=eligible.filter {market(it) && it.symbol.isNotBlank()}.map(::key).distinct()
            .associateWith {key->request {quotes.price(key[0],key[1],key[2],key[3])}}
        (rates.values+prices.values).forEach {it.start()}
        val timestamp = System.currentTimeMillis()
        val results=eligible.map {asset->async {
            try {
                val price = if (market(asset)) {
                    require(asset.symbol.isNotBlank()) { "error_refresh_symbol" }
                    prices.getValue(key(asset)).await().getOrThrow()
                } else null
                val rate = if (asset.currency == base) Quote("1", "quote_identity") else
                    rates.getValue(asset.currency).await().getOrThrow()
                val amount = if (price == null) asset.amount else
                    NativeCore.convert(NativeCore.amount(price.value, 8), 8, decimals(asset.currency), NativeCore.amount(asset.quantity, 8))
                        .also { require(it > 0) { "error_asset_value" } }
                val (fx, converted) = NativeCore.converted(amount, asset.currency, base, rate.value)
                val next = asset.copy(amount = amount, rate = fx, baseAmount = converted,
                    unitPrice = price?.value ?: asset.unitPrice,market=price?.market?.takeIf {it.isNotBlank()}?:asset.market,
                    quoteInfo = listOfNotNull(price?.info,
                        rate.info.takeIf { asset.currency != base }).joinToString("\n"), time = timestamp)
                if (commitLock.withLock {commit(asset, next)}) null else AssetRefreshFailure(asset.name, "error_refresh_changed")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AssetRefreshFailure(asset.name, e.message ?: "error_save_retry")
            }
        }}.awaitAll()
        AssetRefreshResult(results.count {it==null},assets.size-eligible.size,results.filterNotNull())
    }

    private fun Quote.fresh(): Quote {
        require(!info.contains("quote_stale")) { "error_refresh_stale" }
        return this
    }
}
