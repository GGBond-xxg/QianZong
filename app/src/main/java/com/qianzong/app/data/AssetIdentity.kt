package com.qianzong.app.data

/** Quote metadata wins. Small offline fallback for the user's existing holdings; see docs/ASSETS.md. */
fun assetMarket(asset:Asset):String {
    if(asset.category=="虚拟货币") return "虚拟货币"
    if(asset.market.isNotBlank()) return asset.market
    if(asset.category=="美股") return when(asset.symbol.ifBlank {asset.name}.uppercase()) {
        "QQQ","VXUS" -> "NASDAQ"
        "SCHD" -> "NYSE Arca"
        "SGOV" -> "NYSE"
        else -> asset.category
    }
    return asset.category
}

fun normalizedAssetSymbol(category:String,symbol:String):String =
    if(category=="虚拟货币") symbol.trim().lowercase() else symbol.trim().uppercase()
