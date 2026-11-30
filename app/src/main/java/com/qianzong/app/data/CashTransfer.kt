package com.qianzong.app.data

/** Draft accounts become persistent only in the same transaction as the transfer. */
suspend fun prepareTransferAccounts(accounts:List<Asset>,entry:Entry,base:String,quotes:AssetQuotes):List<Asset> {
    val rates=mutableMapOf(base to 100000000L,entry.currency to entry.rate)
    return accounts.map {account ->
        require(account.kind==AssetKind.CASH && account.id in listOf(entry.cashAccountId,entry.transferAccountId) &&
            account.name.isNotBlank() && account.currency in currencies && account.amount>=0) {"error_transfer_accounts"}
        val rate=rates[account.currency]?:NativeCore.amount(quotes.fx(account.currency,base)
            .also {require(!it.info.contains("quote_stale")) {"error_refresh_stale"}}.value,8).also {rates[account.currency]=it}
        val value=if(account.amount==0L) 0L else NativeCore.convert(account.amount,decimals(account.currency),decimals(base),rate)
        require(rate>0 && value>=0) {"error_asset_value"}
        account.copy(rate=rate,baseAmount=value)
    }
}

/** One ledger record owns both sides, so an edit or deletion can reverse them together. */
suspend fun resolveCashTransfer(entry:Entry,source:Asset,target:Asset,received:String,base:String,baseRate:String,quotes:AssetQuotes):Entry {
    require(source.kind==AssetKind.CASH && target.kind==AssetKind.CASH && source.id!=target.id && entry.amount>0) {"error_transfer_accounts"}
    suspend fun rate(from:String,to:String):String=if(from==to) "1" else quotes.fx(from,to)
        .also {require(!it.info.contains("quote_stale")) {"error_refresh_stale"}}.value
    val targetAmount=if(source.currency==target.currency) entry.amount else if(received.isNotBlank()) NativeCore.amount(received,decimals(target.currency))
        else NativeCore.converted(entry.amount,source.currency,target.currency,rate(source.currency,target.currency)).second
    require(targetAmount>0) {"error_transfer_amount"}
    val (fx,value)=NativeCore.converted(entry.amount,source.currency,base,baseRate.ifBlank {rate(source.currency,base)})
    return entry.copy(income=false,category="现金划转",currency=source.currency,rate=fx,baseAmount=value,
        cashAccountId=source.id,transferAccountId=target.id,transferAmount=targetAmount,transferCurrency=target.currency,
        investmentId="",investmentQuantity="",investmentAmount=0,investmentPrice="",settlementRate="")
}
