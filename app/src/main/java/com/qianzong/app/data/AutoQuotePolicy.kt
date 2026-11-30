package com.qianzong.app.data

import kotlin.math.ceil

object AutoQuotePolicy {
    fun requestsPerRefresh(assets:List<Asset>,base:String):Int =
        assets.filter {it.kind==AssetKind.INVESTMENT && it.quantity.isNotBlank() && it.category!="其他资产" && it.symbol.isNotBlank()}
            .map {listOf(it.category,it.symbol.trim().uppercase(),it.currency,it.metalUnit)}.distinct().size +
        assets.map {it.currency}.filter {it!=base}.distinct().size

    // A conservative estimate, not the upstream account's actual usage. Leave room for manual calls.
    fun intervalMinutes(settings:Settings,assets:List<Asset>,onOpen:Boolean=false):Int {
        val budgetFloor=ceil(requestsPerRefresh(assets,settings.base)*1440.0/600/15).toInt()*15
        return maxOf(if(onOpen) 15 else settings.refreshMinutes,15,budgetFloor)
    }
    fun due(settings:Settings,assets:List<Asset>,lastAttempt:Long,now:Long,onOpen:Boolean):Boolean {
        if(!settings.quoteServiceVerified) return false
        if(assets.isEmpty() || requestsPerRefresh(assets,settings.base)==0) return false
        if(if(onOpen) !settings.refreshOnOpen else settings.refreshMinutes<=0) return false
        return lastAttempt==0L || now-lastAttempt>=intervalMinutes(settings,assets,onOpen)*60_000L
    }
}
