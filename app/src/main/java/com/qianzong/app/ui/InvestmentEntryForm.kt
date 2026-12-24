package com.qianzong.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.saveable.rememberSaveable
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
    var quantityMode by mutableStateOf(entry==null || entry.investmentQuantity.isNotBlank() || asset?.quantity?.isNotBlank()==true)
    var actualCash by mutableStateOf(entry?.takeIf {it.investmentId.isNotBlank()}?.let {decimal(it.amount,decimals(it.currency))}?:"")
    var manualCash by mutableStateOf(entry?.investmentId?.isNotBlank()==true)
    fun resetCash() {actualCash="";manualCash=false}
    fun tradeValue(asset:Asset):Long?=runCatching {
        if(asset.quantity.isNotBlank() || quantityMode) NativeCore.convert(NativeCore.amount(price,8),8,decimals(asset.currency),NativeCore.amount(quantity,8))
        else NativeCore.amount(value,decimals(asset.currency))
    }.getOrNull()
    var newId=UUID.randomUUID().toString()
    var cashNewId=UUID.randomUUID().toString()
    fun snapshot()=listOf(selectedId,category,name,symbol,currency,quantity,price,value,fx,cashName,cashBalance,market,metalUnit,newId,cashNewId,quantityMode.toString(),actualCash,manualCash.toString())
    fun asset(assets:List<Asset>):Asset?=if(selectedId==NEW_TRADE_ASSET)
        Asset(id=newId,name=name,category=category,symbol=symbol,currency=currency,amount=0,rate=100000000,baseAmount=0,
            quantity=if(quantityMode || category!="其他资产") "0" else "",unitPrice=price,market=market,metalUnit=metalUnit)
        else assets.find {it.id==selectedId && it.kind==AssetKind.INVESTMENT}
    companion object {
        val Saver=listSaver<InvestmentEntryForm,String>(save={it.snapshot()},restore={v->InvestmentEntryForm().apply {
            selectedId=v[0];category=v[1];name=v[2];symbol=v[3];currency=v[4];quantity=v[5];price=v[6];value=v[7];fx=v[8]
            cashName=v[9];cashBalance=v[10];market=v[11];metalUnit=v[12];newId=v[13];cashNewId=v[14]
            quantityMode=v.getOrNull(15)?.toBooleanStrictOrNull()?: (quantity.isNotBlank() || value.isBlank())
            actualCash=v.getOrNull(16)?:"";manualCash=v.getOrNull(17)?.toBooleanStrictOrNull()?:false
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
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
    Box {
        AppSecondaryButton({open=true},Modifier.fillMaxWidth().testTag("tradeAssetSelector"),enabled=!busy) {
            Text(options.find {it.first==form.selectedId}?.second?:tr("trade_choose_asset"))
        }
        AppOptionsMenu(open,{open=false},options,form.selectedId,{id->
            open=false;form.selectedId=id;form.quantity="";form.value="";form.fx="";form.quantityMode=true;form.resetCash()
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
        CurrencyPicker(form.currency,{form.currency=it;form.price="";form.fx="";onSelectedCurrency(it)},tag="tradeCurrency")
        if(form.category=="贵金属") Choices(listOf("克","金衡盎司"),if(form.metalUnit=="gram") "克" else "金衡盎司") {
            form.metalUnit=if(it=="克") "gram" else "troy_ounce";form.price=""
        }
    }
    val asset=form.asset(assets)
    if(asset!=null && (!income || form.selectedId!=NEW_TRADE_ASSET)) {
        if(asset.quantity.isBlank() || (form.selectedId==NEW_TRADE_ASSET && asset.category=="其他资产")) {
            FullWidthChoices(listOf("quantity" to tr("trade_by_quantity"),"value" to tr("trade_by_value")),if(form.quantityMode) "quantity" else "value") {
                form.quantityMode=it=="quantity";form.quantity="";form.value=""
            }
        }
        val byQuantity=asset.quantity.isNotBlank() || form.quantityMode
        if(byQuantity) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            Text(tr("trade_details",asset.currency),style=MaterialTheme.typography.titleSmall)
            if(asset.category!="其他资产") AppSecondaryButton({
                val request=asset
                val previousPrice=form.price
                form.fetching=true
                scope.launch {
                    try {
                        val quote=vm.investmentQuote(request)
                        val current=form.asset(assets)
                        if(current?.id==request.id && current.category==request.category && current.symbol==request.symbol && current.currency==request.currency && current.metalUnit==request.metalUnit && form.price==previousPrice) {
                            form.price=quote.value;form.market=quote.market
                        }
                    } catch(e:kotlinx.coroutines.CancellationException) {throw e}
                    catch(e:Exception) {onError(tr.error(e))}
                    finally {form.fetching=false}
                }
            },Modifier.testTag("tradeFetchPrice"),enabled=!busy && !form.fetching) {Text(tr(if(form.fetching) "fetching" else "trade_fetch_short"))}
            }
            CompactFormRow({modifier->AppField(form.quantity,{form.quantity=it},tr(if(income) "trade_sell_quantity" else "trade_buy_quantity"),modifier.testTag("tradeQuantity"),KeyboardOptions(keyboardType=KeyboardType.Decimal))},
                {modifier->AppField(form.price,{form.price=it},tr("trade_price_short"),modifier.testTag("tradePrice"),KeyboardOptions(keyboardType=KeyboardType.Decimal))})
        } else AppField(form.value,{form.value=it},tr("trade_value",asset.currency),Modifier.testTag("tradeValue"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
        val value=form.tradeValue(asset)
        value?.let {FormValueSummary(tr("trade_total",money(it,asset.currency)))}
    }
    }
}

@Composable internal fun InvestmentSettlementFields(form:InvestmentEntryForm,income:Boolean,assets:List<Asset>,cashId:String,currency:String,
    base:String,baseRate:String,onBaseRate:(String)->Unit,busy:Boolean,vm:LedgerViewModel,original:Entry?=null) {
    val asset=form.asset(assets)?:return
    val tr=LocalStrings.current
    val settings=LocalSettings.current
    var autoFx by remember(asset.currency,currency,settings.quoteServiceIdentity) {mutableStateOf<String?>(null)}
    var fetching by remember(asset.currency,currency,settings.quoteServiceIdentity) {mutableStateOf(false)}
    var fxError by remember(asset.currency,currency,settings.quoteServiceIdentity) {mutableStateOf(false)}
    var retry by remember {mutableIntStateOf(0)}
    var advanced by rememberSaveable {mutableStateOf(false)}
    LaunchedEffect(asset.currency,currency,settings.quoteServiceIdentity,retry,form.manualCash,form.fx) {
        if(asset.currency==currency || form.fx.isNotBlank() || form.manualCash || autoFx!=null) return@LaunchedEffect
        fetching=true;fxError=false
        try {autoFx=vm.investmentFx(asset.currency,currency).value}
        catch(e:kotlinx.coroutines.CancellationException) {throw e}
        catch(_:Exception) {fxError=true}
        finally {fetching=false}
    }
    val fx=if(asset.currency==currency) "1" else form.fx.ifBlank {autoFx?:""}
    val value=form.tradeValue(asset)
    val estimated=runCatching {value?.let {NativeCore.converted(it,asset.currency,currency,fx).second}}.getOrNull()
    val displayed=if(form.manualCash) form.actualCash else estimated?.let {decimal(it,decimals(currency))}?:""
    SideEffect {if(!form.manualCash && form.actualCash!=displayed) form.actualCash=displayed}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        AppField(displayed,{form.actualCash=it;form.manualCash=true},tr(if(income) "trade_actual_received" else "trade_actual_paid",currency),Modifier.testTag("tradeActualCash"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            Text(tr(when {form.manualCash->"trade_cash_manual";fetching->"fetching";fxError->"trade_fx_unavailable";else->"trade_cash_estimated"}),Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            AppTextButton({form.resetCash();autoFx=null;retry++},Modifier.testTag("tradeRecalculate"),enabled=!busy&&!fetching) {Text(tr("trade_recalculate"))}
        }
        val cash=assets.find {it.id==cashId && it.currency==currency}
        val actual=runCatching {NativeCore.amount(displayed,decimals(currency))}.getOrNull()
        val hasRates=asset.currency!=currency || currency!=base
        val after=if(cash!=null && actual!=null) runCatching {Math.addExact(tradeCashBefore(cash,original),if(income) actual else -actual)}.getOrNull() else null
        if(after!=null || hasRates) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            if(after!=null) Text(tr("loan_balance_after",money(after,currency)),Modifier.weight(1f).testTag("tradeCashBalanceAfter"),style=MaterialTheme.typography.bodySmall,color=if(after<0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            if(hasRates) AppTextButton({advanced=!advanced},Modifier.testTag("tradeRateSettings")) {Text(tr("trade_rate_settings"))}
        }
        if(hasRates) {
            if(advanced) {
                if(asset.currency!=currency) AppField(form.fx,{form.fx=it;form.resetCash()},tr("manual_rate",asset.currency,currency),Modifier.testTag("tradeFx"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
                if(currency!=base) AppField(baseRate,onBaseRate,tr("manual_rate",currency,base),Modifier.testTag("exchangeRate"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
            }
        }
    }
}

internal fun tradeCashBefore(cash:Asset,original:Entry?):Long = Math.addExact(cash.amount,
    original?.takeIf {it.cashAccountId==cash.id}?.let {if(it.income) -it.amount else it.amount}?:0)
