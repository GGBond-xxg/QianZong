package com.qianzong.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.qianzong.app.data.*
import kotlinx.coroutines.launch
import java.util.UUID

internal const val NEW_TRADE_ASSET="new-investment"
internal const val NEW_TRADE_CASH="new-cash"

@Stable internal class InvestmentEntryForm(entry:Entry?=null,asset:Asset?=null) {
    var selectedId by mutableStateOf(entry?.investmentId?:"")
    var category by mutableStateOf("美股")
    var name by mutableStateOf("")
    var symbol by mutableStateOf("")
    var currency by mutableStateOf("USD")
    var quantity by mutableStateOf(entry?.investmentQuantity?:"")
    var price by mutableStateOf(entry?.investmentPrice?:asset?.unitPrice?:"")
    var value by mutableStateOf(entry?.takeIf {it.investmentAmount>0}?.let {decimal(it.investmentAmount,decimals(asset?.currency?:it.currency))}?:"")
    var fx by mutableStateOf(entry?.settlementRate?:"")
    var cashName by mutableStateOf("")
    var cashBalance by mutableStateOf("0")
    var market by mutableStateOf("")
    var metalUnit by mutableStateOf("gram")
    var fetching by mutableStateOf(false)
    var newId=UUID.randomUUID().toString()
    var cashNewId=UUID.randomUUID().toString()
    fun snapshot()=listOf(selectedId,category,name,symbol,currency,quantity,price,value,fx,cashName,cashBalance,market,metalUnit,newId,cashNewId)
    fun asset(assets:List<Asset>):Asset?=if(selectedId==NEW_TRADE_ASSET)
        Asset(id=newId,name=name,category=category,symbol=symbol,currency=currency,amount=0,rate=100000000,baseAmount=0,
            quantity=if(category=="其他资产") "" else "0",unitPrice=price,market=market,metalUnit=metalUnit)
        else assets.find {it.id==selectedId && it.kind==AssetKind.INVESTMENT}
    companion object {
        val Saver=listSaver<InvestmentEntryForm,String>(save={it.snapshot()},restore={v->InvestmentEntryForm().apply {
            selectedId=v[0];category=v[1];name=v[2];symbol=v[3];currency=v[4];quantity=v[5];price=v[6];value=v[7];fx=v[8]
            cashName=v[9];cashBalance=v[10];market=v[11];metalUnit=v[12];newId=v[13];cashNewId=v[14]
        }})
    }
}

@Composable internal fun InvestmentTradeFields(form:InvestmentEntryForm,income:Boolean,assets:List<Asset>,settlementCurrency:String,
    busy:Boolean,vm:LedgerViewModel,onSelectedCurrency:(String)->Unit,onError:(String)->Unit) {
    val tr=LocalStrings.current
    val scope=rememberCoroutineScope()
    var open by remember {mutableStateOf(false)}
    val investments=assets.filter {it.kind==AssetKind.INVESTMENT}
    val options=listOf("" to tr("trade_choose_asset"))+investments.map {it.id to "${it.symbol.ifBlank {it.name}} · ${it.currency}"}+
        if(!income) listOf(NEW_TRADE_ASSET to tr("trade_new_asset")) else emptyList()
    Box {
        AppSecondaryButton({open=true},Modifier.fillMaxWidth().testTag("tradeAssetSelector"),enabled=!busy) {
            Text(options.find {it.first==form.selectedId}?.second?:tr("trade_choose_asset"))
        }
        AppOptionsMenu(open,{open=false},options,form.selectedId,{id->
            open=false;form.selectedId=id;form.quantity="";form.value="";form.fx=""
            form.price=investments.find {it.id==id}?.unitPrice?:""
            form.asset(assets)?.let {onSelectedCurrency(it.currency)}
        })
    }
    if(form.selectedId==NEW_TRADE_ASSET && !income) {
        Picker(tr("asset_type"),assetCategories,form.category,{
            form.category=it;form.price="";form.symbol="";form.market="";form.fx=""
            if(it=="美股" || it=="A股") {form.currency=if(it=="A股") "CNY" else "USD";onSelectedCurrency(form.currency)}
        },tag="tradeTypeSelector")
        if(form.category=="其他资产") AppField(form.name,{form.name=it.take(80)},tr("trade_asset_name"),Modifier.testTag("tradeName"),supportingText=tr("trade_asset_name_hint"))
        else {
        val symbolKey=when(form.category) {
            "A股"->"cn_stock_symbol";"虚拟货币"->"crypto_symbol";"贵金属"->"metal_symbol";"外汇"->"forex_symbol";else->"stock_symbol"
        }
        AppField(form.symbol,{form.symbol=it.take(80);form.price="";form.market=""},tr(symbolKey),Modifier.testTag("tradeSymbol"),supportingText=tr(symbolKey+"_hint"))
        }
        Picker(tr("valuation_currency"),currencies,form.currency,{form.currency=it;form.price="";form.fx="";onSelectedCurrency(it)},tag="tradeCurrency")
        if(form.category=="贵金属") Choices(listOf("克","金衡盎司"),if(form.metalUnit=="gram") "克" else "金衡盎司") {
            form.metalUnit=if(it=="克") "gram" else "troy_ounce";form.price=""
        }
    }
    val asset=form.asset(assets)
    if(asset!=null && (!income || form.selectedId!=NEW_TRADE_ASSET)) {
        Text(tr(if(income) "trade_sell_note" else "trade_buy_note"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(asset.quantity.isNotBlank()) {
            AppField(form.quantity,{form.quantity=it},tr(if(income) "trade_sell_quantity" else "trade_buy_quantity"),Modifier.testTag("tradeQuantity"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
            AppField(form.price,{form.price=it},tr("trade_price",asset.currency),Modifier.testTag("tradePrice"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
            if(asset.category!="其他资产") AppSecondaryButton({
                val request=asset
                form.fetching=true
                scope.launch {
                    try {
                        val quote=vm.investmentQuote(request)
                        val current=form.asset(assets)
                        if(current?.id==request.id && current.category==request.category && current.symbol==request.symbol && current.currency==request.currency && current.metalUnit==request.metalUnit) {
                            form.price=quote.value;form.market=quote.market
                        }
                    } catch(e:kotlinx.coroutines.CancellationException) {throw e}
                    catch(e:Exception) {onError(tr.error(e))}
                    finally {form.fetching=false}
                }
            },Modifier.fillMaxWidth().testTag("tradeFetchPrice"),enabled=!busy && !form.fetching) {Text(tr(if(form.fetching) "fetching" else "fetch_price"))}
        } else AppField(form.value,{form.value=it},tr("trade_value",asset.currency),Modifier.testTag("tradeValue"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
        val value=runCatching {if(asset.quantity.isNotBlank()) NativeCore.convert(NativeCore.amount(form.price,8),8,decimals(asset.currency),NativeCore.amount(form.quantity,8)) else NativeCore.amount(form.value,decimals(asset.currency))}.getOrNull()
        value?.let {Text(tr("trade_total",money(it,asset.currency)),style=MaterialTheme.typography.titleMedium)}
        if(asset.currency!=settlementCurrency) {
            AppField(form.fx,{form.fx=it},tr("manual_rate",asset.currency,settlementCurrency),Modifier.testTag("tradeFx"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
            Text(tr("trade_auto_fx"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
