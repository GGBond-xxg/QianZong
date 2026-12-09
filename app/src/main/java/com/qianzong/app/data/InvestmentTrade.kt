package com.qianzong.app.data

data class InvestmentTradeDraft(
    val asset:Asset, val isNew:Boolean, val quantity:String, val price:String, val value:String,
    val settlementRate:String = "", val baseRate:String = "", val newCash:Asset? = null,
    val actualCashAmount:String = ""
)
data class ResolvedInvestmentTrade(val entry:Entry,val newAssets:List<Asset>)

/** Amounts stay in their original currencies; the entry records the actual cash settlement. */
suspend fun resolveInvestmentTrade(entry:Entry,draft:InvestmentTradeDraft,base:String,quotes:AssetQuotes):ResolvedInvestmentTrade {
    require(draft.asset.kind==AssetKind.INVESTMENT && (!draft.isNew || !entry.income)) {"error_trade_asset"}
    val rates=mutableMapOf<Pair<String,String>,String>()
    suspend fun fx(from:String,to:String,manual:String=""):String {
        if(from==to) return "1"
        if(manual.isNotBlank()) {NativeCore.amount(manual,8);return manual}
        return rates.getOrPut(from to to) {
            quotes.fx(from,to).also {require(!it.info.contains("quote_stale")) {"error_refresh_stale"}}.value
        }
    }
    val asset=draft.asset
    val byQuantity=asset.quantity.isNotBlank() || draft.quantity.isNotBlank()
    val quantity=if(byQuantity) NativeCore.amount(draft.quantity,8) else null
    val quote=if(byQuantity && draft.price.isBlank()) {
        require(asset.category!="其他资产") {"error_manual_asset"}
        quotes.price(asset.category,normalizedAssetSymbol(asset.category,asset.symbol),asset.currency,asset.metalUnit)
            .also {require(!it.info.contains("quote_stale")) {"error_refresh_stale"}}
    } else null
    val price=if(byQuantity) quote?.value?:draft.price else ""
    val tradeValue=if(quantity!=null) NativeCore.convert(NativeCore.amount(price,8),8,decimals(asset.currency),quantity)
        else NativeCore.amount(draft.value,decimals(asset.currency))
    require(tradeValue>0) {"error_asset_value"}
    val actual=draft.actualCashAmount.takeIf {it.isNotBlank()}?.let {NativeCore.amount(it,decimals(entry.currency))}
    val settlement=if(actual!=null && asset.currency!=entry.currency) {
        java.math.BigDecimal.valueOf(actual,decimals(entry.currency)).divide(java.math.BigDecimal.valueOf(tradeValue,decimals(asset.currency)),8,java.math.RoundingMode.HALF_UP)
            .toPlainString().also {NativeCore.amount(it,8)}
    } else if(actual!=null) "1" else fx(asset.currency,entry.currency,draft.settlementRate)
    val cashAmount=actual?:NativeCore.converted(tradeValue,asset.currency,entry.currency,settlement).second
    require(cashAmount>0) {"error_asset_value"}
    val entryRate=fx(entry.currency,base,draft.baseRate)
    val (rate,baseAmount)=NativeCore.converted(cashAmount,entry.currency,base,entryRate)
    val newAssets=mutableListOf<Asset>()
    if(draft.isNew) {
        val symbol=normalizedAssetSymbol(asset.category,asset.symbol)
        val name=if(asset.category=="其他资产") asset.name.trim() else symbol
        require(name.isNotBlank()) {"error_asset_name"}
        val assetRate=NativeCore.amount(java.math.BigDecimal(settlement).multiply(java.math.BigDecimal(entryRate))
            .setScale(8,java.math.RoundingMode.HALF_UP).toPlainString(),8)
        newAssets+=asset.copy(name=name,symbol=symbol,amount=0,baseAmount=0,rate=assetRate,
            quantity=if(byQuantity) "0" else "",unitPrice=price,market=quote?.market?:asset.market,quoteInfo=quote?.info?:asset.quoteInfo)
    }
    draft.newCash?.let {cash ->
        require(cash.kind==AssetKind.CASH && cash.currency==entry.currency && cash.id==entry.cashAccountId && cash.name.isNotBlank() && cash.amount>=0) {"error_cash_currency"}
        newAssets+=cash.copy(rate=rate,baseAmount=NativeCore.convert(cash.amount,decimals(cash.currency),decimals(base),rate))
    }
    return ResolvedInvestmentTrade(entry.copy(amount=cashAmount,rate=rate,baseAmount=baseAmount,
        category=if(entry.income) "理财卖出" else "理财买入",investmentId=asset.id,
        investmentQuantity=if(quantity!=null) decimal(quantity,8) else "",investmentAmount=tradeValue,
        investmentPrice=price,settlementRate=settlement),newAssets)
}
