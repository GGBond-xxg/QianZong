package com.qianzong.app.data

/** Resolve only missing market values. Fully filled manual/offline drafts remain saveable. */
suspend fun resolveAssetDraft(draft:Asset,rateText:String,base:String,quotes:AssetQuotes,allowZero:Boolean=false):Asset {
    val symbol=normalizedAssetSymbol(draft.category,draft.symbol)
    val name=if(draft.category=="其他资产") draft.name.trim() else symbol
    require(name.isNotBlank()) {if(draft.category=="其他资产") "error_asset_name" else "error_symbol"}
    val quantity=if(draft.quantity.isNotBlank()) NativeCore.parse(draft.quantity.trim(),8).also {require(it>0 || (allowZero && it==0L)) {"error_asset_value"}} else null
    val quote=if(quantity!=null && draft.unitPrice.isBlank()) {
        require(draft.category!="其他资产") {"error_manual_asset"}
        quotes.price(draft.category,symbol,draft.currency,draft.metalUnit).also {
            require(!it.info.contains("quote_stale")) {"error_refresh_stale"}
        }
    } else null
    val price=quote?.value?:draft.unitPrice
    val amount=if(quantity==null) draft.amount else if(quantity==0L) 0L else
        NativeCore.convert(NativeCore.amount(price,8),8,decimals(draft.currency),quantity)
    require(amount>0 || ((allowZero || draft.kind==AssetKind.CASH) && amount==0L)) {"error_asset_value"}
    val rate=if(draft.currency==base) "1" else rateText.ifBlank {
        quotes.fx(draft.currency,base).also {require(!it.info.contains("quote_stale")) {"error_refresh_stale"}}.value
    }
    val (fx,converted)=NativeCore.converted(amount,draft.currency,base,rate)
    return draft.copy(name=name,symbol=symbol,unitPrice=price,amount=amount,rate=fx,baseAmount=converted,
        market=quote?.market?.takeIf {it.isNotBlank()}?:draft.market,quoteInfo=quote?.info?:draft.quoteInfo)
}
