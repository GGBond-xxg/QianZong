@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.qianzong.app.ui

import androidx.compose.material.icons.outlined.ChevronRight

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Check
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.qianzong.app.data.*
import kotlinx.coroutines.launch
import java.io.File
import java.time.*
import java.time.format.DateTimeFormatter

class PageExitHandle {var request:((()->Unit)->Unit)={it()}}
internal val LocalCompactForms=staticCompositionLocalOf {false}
@Composable fun EditorWindow(title:String,busy:Boolean,onClose:()->Unit,hasUnsavedChanges:Boolean=false,exitHandle:PageExitHandle?=null,content:@Composable ColumnScope.()->Unit) {
    val tr=LocalStrings.current
    PredictivePage(busy,hasUnsavedChanges,onClose) {close->
        val dismiss=LocalPageDismiss.current
        SideEffect {exitHandle?.request=dismiss}
        CompositionLocalProvider(LocalCompactForms provides true) {
        ThemeCanvas(Modifier.fillMaxSize()) {
            val chrome=rememberPageChromeState()
            val scroll=rememberScrollState()
            ObservePageScroll(scroll,chrome)
            PageChromeLayout(chrome,Modifier.fillMaxSize().imePadding(),
                header={AppPageHeader(title,onBack=close,busy=busy,backTag="editorClose",titleTag="editorTitle")}) {
                Box(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter) {
                    Column(Modifier.widthIn(max=640.dp).fillMaxWidth().testTag("editorScroll").verticalScroll(scroll)
                        .navigationBarsPadding()
                        .padding(horizontal=20.dp).padding(top=LocalPageTopPadding.current+4.dp,bottom=24.dp),
                        verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
                }
            }
        }
        }
    }
}
@Composable fun Confirm(title:String,text:String,onDismiss:()->Unit,onConfirm:()->Unit) {
    val tr=LocalStrings.current
    AppModal(true,title,onDismiss) {
        Text(text,Modifier.testTag("confirmationText"),style=MaterialTheme.typography.bodyLarge)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            AppSecondaryButton(onDismiss,Modifier.weight(1f)) {Text(tr("cancel"))}
            AppButton(tr("confirm"),onConfirm,Modifier.weight(1f))
        }
    }
}
@Composable fun EntryEditor(original:Entry?,settings:Settings,vm:LedgerViewModel,onClose:()->Unit) {
    val tr=LocalStrings.current
    val exit=remember {PageExitHandle()}
    var income by rememberSaveable {mutableStateOf(original?.income?:false)}
    var amount by rememberSaveable {mutableStateOf(original?.let {decimal(it.amount,decimals(it.currency))}?:"")}
    var currency by rememberSaveable {mutableStateOf(original?.currency?:settings.base)}
    var rate by rememberSaveable {mutableStateOf(original?.let {decimal(it.rate,8)}?:"")}
    var category by rememberSaveable {mutableStateOf(original?.category?:"吃饭")}
    var cashId by rememberSaveable {mutableStateOf(original?.cashAccountId?:"")}
    val initialTime=rememberSaveable {original?.time?:System.currentTimeMillis()}
    var time by rememberSaveable {mutableLongStateOf(initialTime)}
    val ledger by vm.state.collectAsState()
    val investmentForm=rememberSaveable(saver=InvestmentEntryForm.Saver) {InvestmentEntryForm(original,ledger.assets.find {it.id==original?.investmentId})}
    val initialInvestmentForm=remember {investmentForm.snapshot()}
    val investmentTrade=category=="理财买入" || category=="理财卖出"
    val transfer=category=="现金划转"
    val transferDrafts=rememberSaveable(saver=TransferAccountDrafts.Saver) {TransferAccountDrafts()}
    val transferAccounts=ledger.assets+transferDrafts.accounts
    LaunchedEffect(transfer) {if(!transfer && transferDrafts.accounts.any {it.id==cashId}) cashId=""}
    var transferTarget by rememberSaveable {mutableStateOf(original?.transferAccountId?:"")}
    var transferReceived by rememberSaveable {mutableStateOf(original?.takeIf {it.isTransfer}?.let {decimal(it.transferAmount,decimals(it.transferCurrency))}?:"")}
    val initialReceived=remember {transferReceived}
    val categories=entryCategories(income,ledger.categories,original?.category?.takeIf {income==original.income})
    LaunchedEffect(categories) {if(category !in categories) category=categories.firstOrNull()?:""}
    var addingCategory by rememberSaveable {mutableStateOf(false)}
    var note by rememberSaveable {mutableStateOf(original?.note?:"")}
    var photo by rememberSaveable {mutableStateOf(original?.photo?:"")}
    var error by rememberSaveable {mutableStateOf<String?>(null)}
    var busy by remember {mutableStateOf(false)}
    var delete by remember {mutableStateOf(false)}
    var discard by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {uri->if(uri!=null) {busy=true;scope.launch {runCatching {vm.importPhoto(uri)}.onSuccess {photo=it}.onFailure {error=tr("error_photo_detail" ,tr.error(it))};busy=false}}}
    val dirty = transferTarget!=(original?.transferAccountId?:"") || transferReceived!=initialReceived || investmentForm.snapshot()!=initialInvestmentForm || if(original==null) {
        listOf(amount,rate,note,photo,cashId).any {it.isNotBlank()} || time!=initialTime
    } else {
        amount!=decimal(original.amount,decimals(original.currency)) || income!=original.income ||
            currency!=original.currency || category!=original.category || note!=original.note ||
            cashId!=original.cashAccountId || photo!=original.photo || time!=original.time || rate!=decimal(original.rate,8)
    }
    val close = {if(dirty) discard=true else onClose()}
    EditorWindow(if(original==null) tr("add_entry") else tr("edit_entry"),busy,close,dirty,exit) {
        val dismiss=LocalPageDismiss.current
        val changeDirection:(Boolean)->Unit={
            if(income!=it) investmentForm.resetCash()
            income=it;category=entryCategories(income,ledger.categories).let {available->(if(investmentTrade) {if(income) "理财卖出" else "理财买入"} else if(income) "工资" else "吃饭").takeIf {it in available}?:available.firstOrNull()?:""}
            if(income && investmentForm.selectedId==NEW_TRADE_ASSET) investmentForm.selectedId=""
            error=null
        }
        IncomeExpenseChoice(income,changeDirection)
        Picker(tr("choose_category"),categories,category,{category=it;error=null;if(it !in listOf("理财买入","理财卖出") && cashId==NEW_TRADE_CASH) cashId=""},tag="categorySelector",extraLabel=tr("manage_categories"),onExtra={addingCategory=true})
        if(transfer) CashTransferFields(transferAccounts,cashId,transferTarget,amount,transferReceived,!busy,
            defaultCurrency=currency,onCreate={account,isSource->
                transferDrafts.accounts.add(account)
                if(isSource) {cashId=account.id;currency=account.currency;rate=""} else transferTarget=account.id
                transferReceived=""
            },
            onSource={cashId=it;transferAccounts.find {a->a.id==it}?.let {a->currency=a.currency};rate="";transferReceived="";if(transferTarget==it) transferTarget=""},
            onTarget={transferTarget=it;transferReceived=""},onAmount={amount=it},onReceived={transferReceived=it})
        if(!investmentTrade && !transfer) CompactFormRow(
            {AppField(amount,{amount=it},tr("amount"),it.testTag("amount"),KeyboardOptions(keyboardType=KeyboardType.Decimal))},
            {modifier->Box(modifier) {CurrencyPicker(currency,{currency=it;rate="";cashId=""},tag="entryCurrency")}})
        if(investmentTrade) InvestmentTradeFields(investmentForm,income,ledger.assets,currency,busy,vm,
            onSelectedCurrency={if(cashId.isBlank()) {currency=it;rate=""}},onError={error=it})
        if(!transfer) {
        if(investmentTrade && (cashId.isBlank() || cashId==NEW_TRADE_CASH)) CurrencyPicker(currency,{currency=it;rate="";cashId="";investmentForm.fx="";investmentForm.resetCash()})
        Box {
            var open by remember {mutableStateOf(false)}
            val accounts=listOf("" to tr("cash_none"))+ledger.assets.filter {it.kind==AssetKind.CASH}.map {it.id to "${it.name} · ${money(it.amount,it.currency)}"}+
                if(investmentTrade) listOf(NEW_TRADE_CASH to tr("trade_new_cash")) else emptyList()
            AppSecondaryButton({open=true},Modifier.fillMaxWidth().heightIn(min=52.dp).testTag("cashAccountSelector").semantics {contentDescription=tr("cash_account")},enabled=!busy) {
                Text((accounts.firstOrNull {it.first==cashId}?.second?:tr("cash_none")),Modifier.weight(1f))
                Icon(androidx.compose.material.icons.Icons.Outlined.ExpandMore,null)
            }
            AppOptionsMenu(open,{open=false},accounts,cashId,{id->
                open=false;cashId=id;investmentForm.fx=""
                ledger.assets.find {it.id==id}?.let {if(currency!=it.currency) {currency=it.currency;rate="";investmentForm.resetCash()}}
            })
        }
        if(investmentTrade && cashId==NEW_TRADE_CASH) {
            AppField(investmentForm.cashName,{investmentForm.cashName=it.take(80)},tr("cash_account_name"),Modifier.testTag("tradeCashName"))
            AppField(investmentForm.cashBalance,{investmentForm.cashBalance=it},tr("trade_opening_balance",currency),Modifier.testTag("tradeCashBalance"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
        }
        if(investmentTrade) InvestmentSettlementFields(investmentForm,income,ledger.assets,cashId,currency,settings.base,rate,{rate=it},busy,vm,original)
        }
        if(currency!=settings.base && !investmentTrade) {
            ExchangeRateControl(settings,currency,rate,!busy,"exchangeRate") {rate=it}
        }
        val preview=if(investmentTrade) null else runCatching {NativeCore.converted(NativeCore.amount(amount,decimals(currency)),currency,settings.base,rate).second}.getOrNull()
        if(preview!=null && currency!=settings.base) FormValueSummary(tr("converted_amount",money(preview,settings.base)))
        DateTimeControls(time,{time=it},compact=true)
        AppField(note,{note=it.take(1000)},tr("note_optional"),Modifier.testTag("entryNote"),singleLine=false)
        AppSecondaryButton(onClick={picker.launch("image/*")},enabled=!busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {Text(if(photo.isBlank()) tr("add_receipt") else tr("replace_receipt"))}
        if(photo.isNotBlank()) {
            AsyncImage(File(context.filesDir,"receipts/$photo"),tr("receipt_image"),Modifier.fillMaxWidth().height(220.dp))
            AppTextButton(onClick={photo=""}) {Text(tr("remove_receipt"))}
        }
        if(error!=null) Text(tr.error(error!!),color=MaterialTheme.colorScheme.error)
        FormActions(original!=null,save={actionModifier->AppButton(if(original==null) tr("save_entry") else tr("save_changes"),onClick={
            busy=true;error=null
            scope.launch {
                runCatching {
                    require(category in categories) {tr("error_category")}
                    if(transfer) {
                        val source=transferAccounts.find {it.id==cashId}?:error("error_transfer_accounts")
                        val target=transferAccounts.find {it.id==transferTarget}?:error("error_transfer_accounts")
                        val entry=Entry(income=false,amount=NativeCore.amount(amount,decimals(source.currency)),currency=source.currency,
                            rate=0,baseAmount=0,category="现金划转",time=time,note=note.trim().ifBlank {"${source.name} → ${target.name}"},photo=photo,cashAccountId=cashId)
                        vm.saveTransfer(if(original==null) entry else entry.copy(id=original.id),target.id,transferReceived,rate,
                            transferDrafts.accounts.filter {it.id==cashId || it.id==transferTarget})
                    } else if(investmentTrade) {
                        val asset=investmentForm.asset(ledger.assets)?:error(tr("error_trade_asset"))
                        NativeCore.amount(investmentForm.actualCash,decimals(currency))
                        val newCash=if(cashId==NEW_TRADE_CASH) Asset(id=investmentForm.cashNewId,name=investmentForm.cashName.trim(),category="其他资产",kind=AssetKind.CASH,
                            currency=currency,amount=nonnegativeAmount(investmentForm.cashBalance,currency),rate=0,baseAmount=0) else null
                        val entry=Entry(income=income,amount=0,currency=currency,rate=0,baseAmount=0,category=category,time=time,
                            note=note.trim().ifBlank {asset.symbol.ifBlank {asset.name}},photo=photo,cashAccountId=newCash?.id?:cashId)
                        vm.saveInvestmentEntry(if(original==null) entry else entry.copy(id=original.id),InvestmentTradeDraft(asset,
                            investmentForm.selectedId==NEW_TRADE_ASSET,if(asset.quantity.isNotBlank() || investmentForm.quantityMode) investmentForm.quantity else "",
                            investmentForm.price,investmentForm.value,investmentForm.fx,rate,newCash,investmentForm.actualCash))
                    } else {
                        val value=NativeCore.amount(amount,decimals(currency))
                        val (fx,base)=NativeCore.converted(value,currency,settings.base,rate)
                        val entry=Entry(income=income,amount=value,currency=currency,rate=fx,baseAmount=base,category=category,time=time,note=note.trim(),photo=photo,cashAccountId=cashId.takeUnless {it==NEW_TRADE_CASH}?:"")
                        vm.save(if(original==null) entry else entry.copy(id=original.id))
                    }
                }.onSuccess {dismiss(onClose)}.onFailure {error=tr.error(it);busy=false}
            }
        },modifier=actionModifier.testTag("saveEntry"),enabled=!busy && !investmentForm.fetching)},delete={actionModifier->
            AppSecondaryButton(onClick={delete=true},enabled=!busy,modifier=actionModifier.testTag("deleteEntry")) {Text(tr("delete_short"),color=MaterialTheme.colorScheme.error)}
        })
    }
    if(addingCategory) CategoryManager(income,ledger.categories,vm,{addingCategory=false}) {category=it;addingCategory=false}
    if(discard) Confirm(tr("discard_title"),tr("discard_entry_body"),{discard=false},{discard=false;exit.request(onClose)})
    if(delete && original!=null) Confirm(tr("delete_entry_title"),tr("delete_entry_body"),{delete=false},{delete=false;busy=true;scope.launch {runCatching {vm.delete(original)}.onSuccess {exit.request(onClose)}.onFailure {error=tr.error(it)};busy=false}})
}
@Composable fun AssetEditor(original:Asset?,settings:Settings,vm:LedgerViewModel,onClose:()->Unit) {
    val tr=LocalStrings.current
    val exit=remember {PageExitHandle()}
    var name by rememberSaveable {mutableStateOf(original?.name?:"")}
    var category by rememberSaveable {mutableStateOf(original?.category?:"其他资产")}
    var kind by rememberSaveable {mutableStateOf(original?.kind?:AssetKind.CASH)}
    var currency by rememberSaveable {mutableStateOf(original?.currency?:settings.base)}
    var rate by rememberSaveable {mutableStateOf(original?.let {decimal(it.rate,8)}?:"")}
    var amount by rememberSaveable {mutableStateOf(original?.let {decimal(it.amount,decimals(it.currency))}?:"")}
    var quantity by rememberSaveable {mutableStateOf(original?.quantity?:"")}
    var price by rememberSaveable {mutableStateOf(original?.unitPrice?:"")}
    var calculated by rememberSaveable {mutableStateOf(original?.quantity?.isNotBlank()==true)}
    var symbol by rememberSaveable {mutableStateOf(original?.symbol?:"")}
    var metalUnit by rememberSaveable {mutableStateOf(original?.metalUnit?:"gram")}
    var quoteInfo by rememberSaveable {mutableStateOf(original?.quoteInfo?:"")}
    var market by rememberSaveable {mutableStateOf(original?.market?:"")}
    var fetching by remember {mutableStateOf(false)}
    var note by rememberSaveable {mutableStateOf(original?.note?:"")}
    var error by remember {mutableStateOf<String?>(null)}
    var busy by remember {mutableStateOf(false)}
    var delete by remember {mutableStateOf(false)}
    var discard by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val dirty=if(original==null) {
        listOf(name,rate,amount,quantity,price,note,symbol).any {it.isNotBlank()}
    } else {
        kind!=original.kind || calculated!=original.quantity.isNotBlank() || name!=original.name || category!=original.category ||
            currency!=original.currency || rate!=decimal(original.rate,8) ||
            amount!=decimal(original.amount,decimals(original.currency)) || quantity!=original.quantity ||
            price!=original.unitPrice || note!=original.note || symbol!=original.symbol || metalUnit!=original.metalUnit
    }
    fun assetValue():Long = if(calculated) {
        val unit=NativeCore.amount(price,8)
        val qty=NativeCore.amount(quantity,8)
        NativeCore.convert(unit,8,decimals(currency),qty).also {require(it>0) {tr("error_asset_value")}}
    } else if(kind==AssetKind.CASH || original?.amount==0L) nonnegativeAmount(amount,currency) else NativeCore.amount(amount,decimals(currency))
    EditorWindow(if(original==null) tr("add_asset") else tr("edit_asset"),busy,{if(dirty) discard=true else onClose()},dirty,exit) {
        val dismiss=LocalPageDismiss.current
        FullWidthChoices(AssetKind.entries.map {it.name to tr(it.labelKey)},kind.name) {
            kind=AssetKind.valueOf(it);calculated=kind==AssetKind.INVESTMENT
            category=if(kind==AssetKind.CASH) "其他资产" else "美股";price="";quantity="";symbol="";quoteInfo="";market=""
            if(original==null) {currency=if(kind==AssetKind.CASH) settings.base else "USD";rate=""}
        }
        if(kind==AssetKind.INVESTMENT) Picker(tr("asset_type"),assetCategories,category,{if(category!=it) price="";category=it;quoteInfo="";market="";if(original==null && amount.isBlank() && price.isBlank() && quantity.isBlank()) {calculated=it!="其他资产";currency=if(it=="A股") "CNY" else if(it=="美股") "USD" else currency;rate=""}},tag="assetTypeSelector")
        if(category=="其他资产") AppField(name,{name=it.take(80)},tr(if(kind==AssetKind.CASH) "cash_account_name" else "asset_name"),Modifier.testTag("assetName"))
        if(calculated || category!="其他资产") CurrencyPicker(currency,{currency=it;rate="";quoteInfo="";if(category!="其他资产") price=""},tag="assetCurrency")
        if(category!="其他资产") Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            val symbolKey=when(category) {"美股"->"stock_symbol";"A股"->"cn_stock_symbol";"虚拟货币"->"crypto_symbol";"贵金属"->"metal_symbol";else->"forex_symbol"}
            AppField(symbol,{symbol=it.take(80);quoteInfo="";market="";price=""},tr(symbolKey),Modifier.testTag("assetSymbol"),supportingText=tr(symbolKey+"_hint"))
            if(category=="贵金属") Choices(listOf("克","金衡盎司"),if(metalUnit=="gram") "克" else "金衡盎司",{metalUnit=if(it=="克") "gram" else "troy_ounce";quoteInfo="";price=""})
            AppTextButton(onClick={
                val requestCategory=category;val requestSymbol=symbol;val requestCurrency=currency;val requestUnit=metalUnit
                fetching=true;error=null
                scope.launch {
                    runCatching {QuoteClient(settings).price(requestCategory,requestSymbol,requestCurrency,requestUnit)}
                        .onSuccess {q->if(category==requestCategory && symbol==requestSymbol && currency==requestCurrency && metalUnit==requestUnit) {price=q.value;quoteInfo=q.info;market=q.market;calculated=true}}
                        .onFailure {error=tr.error(it)}
                    fetching=false
                }
            },enabled=!fetching&&!busy) {Text(if(fetching) tr("fetching") else tr("fetch_price"))}
            if(quoteInfo.isNotBlank()) Text(tr.quote(quoteInfo),style=MaterialTheme.typography.bodySmall)
        }
        if(kind==AssetKind.INVESTMENT) FullWidthChoices(listOf("直接填总价值","数量 × 单价").map {it to tr.label(it)},if(calculated) "数量 × 单价" else "直接填总价值") {calculated=it=="数量 × 单价"}
        if(calculated) {
            CompactFormRow({AppField(quantity,{quantity=it},tr("asset_quantity"),it.testTag("assetQuantity"),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))},
                {AppField(price,{price=it;quoteInfo=""},tr("asset_price" ,currency),it.testTag("assetPrice"),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))})
        } else if(category=="其他资产") CompactFormRow(
            {AppField(amount,{amount=it},tr(if(kind==AssetKind.CASH) "cash_account_balance" else "asset_total",currency),it.testTag("assetAmount"),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))},
            {modifier->Box(modifier) {CurrencyPicker(currency,{currency=it;rate="";quoteInfo=""},tag="assetCurrency")}})
        else AppField(amount,{amount=it},tr("asset_total",currency),Modifier.testTag("assetAmount"),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
        if(currency!=settings.base) {
            ExchangeRateControl(settings,currency,rate,!busy,"assetRate") {rate=it}
            LaunchedEffect(currency,settings.base,settings.quoteServiceIdentity) {
                if(rate.isBlank()) QuoteClient.cachedFx(settings,currency,settings.base)?.let {rate=it.value}
            }
        }
        val preview=runCatching {NativeCore.converted(assetValue(),currency,settings.base,rate).second}.getOrNull()
        if(preview!=null && (calculated || currency!=settings.base)) FormValueSummary(tr("valuation_total",money(preview,settings.base)))
        AppField(note,{note=it.take(1000)},tr("note_optional"),singleLine=false)
        if(original!=null) Text(tr("valuation_updated",Instant.ofEpochMilli(original.time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(error!=null) Text(tr.error(error!!),color=MaterialTheme.colorScheme.error)
        FormActions(original!=null,save={actionModifier->AppButton(tr("save_asset"),{
            busy=true;error=null;scope.launch {
                runCatching {
                    require(!calculated || quantity.isNotBlank()) {tr("error_asset_quantity")}
                    val asset=Asset(name=name.trim(),category=category,amount=if(calculated) 0 else if(kind==AssetKind.CASH || original?.amount==0L) nonnegativeAmount(amount,currency) else NativeCore.amount(amount,decimals(currency)),currency=currency,rate=0,baseAmount=0,quantity=if(calculated) quantity else "",unitPrice=if(calculated) price else "",note=note.trim(),symbol=symbol.trim(),metalUnit=metalUnit,quoteInfo=if(calculated) quoteInfo else "",market=market,kind=kind)
                    vm.saveAssetDraft(if(original==null) asset else asset.copy(id=original.id),rate)
                }.onSuccess {dismiss(onClose)}.onFailure {error=tr.error(it)};busy=false
            }
        },actionModifier.testTag("saveAsset"),!busy&&!fetching)},delete={actionModifier->
            AppSecondaryButton(onClick={delete=true},modifier=actionModifier.testTag("deleteAsset"),enabled=!busy) {Text(tr("delete_short"),color=MaterialTheme.colorScheme.error)}
        })
    }
    if(discard) Confirm(tr("discard_title"),tr("discard_asset_body"),{discard=false},{discard=false;exit.request(onClose)})
    if(delete && original!=null) Confirm(tr("delete_asset_title"),tr("delete_asset_body"),{delete=false},{delete=false;busy=true;scope.launch {runCatching {vm.delete(original)}.onSuccess {exit.request(onClose)}.onFailure {error=tr.error(it)};busy=false}})
}
@Composable fun SettingsEditor(state:LedgerState,vm:LedgerViewModel,onAbout:()->Unit={},onClose:()->Unit) {
    val tr=LocalStrings.current
    val exit=remember {PageExitHandle()}
    val settings=state.settings
    val scope=rememberCoroutineScope()
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    fun update(value:Settings) {if(!busy) {busy=true;error=null;scope.launch {runCatching {vm.settings(value)}.onFailure {error=tr.error(it)};busy=false}}}
    var apiUrl by rememberSaveable {mutableStateOf(settings.apiUrl)}
    var apiToken by rememberSaveable {mutableStateOf(settings.apiToken)}
    var verifiedService by rememberSaveable {mutableStateOf(settings.quoteVerification)}
    val serviceDraft=settings.copy(apiUrl=apiUrl,apiToken=apiToken,quoteVerification=verifiedService)
    var connection by remember {mutableStateOf<String?>(null)}
    var discard by remember {mutableStateOf(false)}
    val dirty=apiUrl!=settings.apiUrl || apiToken!=settings.apiToken
    var pendingBase by remember {mutableStateOf<String?>(null)}
    fun testService(save:Boolean) {
        if(busy) return
        val tested=try {
            serviceDraft.copy(apiUrl=QuoteClient.validateAddress(apiUrl),apiToken=apiToken.trim())
        } catch(e:Exception) {error=tr.error(e);return}
        if(save) {apiUrl=tested.apiUrl;apiToken=tested.apiToken}
        busy=true;error=null;connection=null
        scope.launch {
            fun stillEditingTestedService()=settings.copy(apiUrl=apiUrl,apiToken=apiToken).quoteServiceIdentity==tested.quoteServiceIdentity
            try {
                // Persist first. A network failure must not discard the user's new configuration.
                if(save) vm.settings(tested)
                val quote=vm.testQuoteService(tested)
                if(tested.quoteServiceIdentity==vm.state.value.settings.quoteServiceIdentity)
                    vm.settings(vm.state.value.settings.copy(quoteVerification=tested.quoteServiceIdentity))
                if(stillEditingTestedService()) {
                    verifiedService=tested.quoteServiceIdentity
                    connection=tr("connection_success",quote.value,tr.quote(quote.info))
                }
            } catch(e:kotlinx.coroutines.CancellationException) {throw e}
            catch(e:Exception) {
                if(tested.quoteServiceIdentity==vm.state.value.settings.quoteServiceIdentity)
                    runCatching {vm.settings(vm.state.value.settings.copy(quoteVerification=""))}
                if(stillEditingTestedService()) {verifiedService="";connection=tr.error(e)}
            } finally {busy=false}
        }
    }
    EditorWindow(tr("settings_title"),busy,{if(dirty) discard=true else onClose()},dirty,exit) {
        SettingsSection(tr("language_label")) {
            nativeRow {SettingDropdown(tr("language_label"),listOf("zh-CN" to tr("language_simplified"),"zh-TW" to tr("language_traditional"),"en" to "English","system" to "跟随系统"),settings.language,{update(settings.copy(language=it))},!busy,"languageSelector")}
        }
        SettingsSection(tr("appearance_label")) {
            nativeRow {SettingDropdown(tr("theme_label"),AppStyle.entries.map {it to it.label},settings.style,{update(settings.copy(style=it))},!busy,"themeSelector")}
            nativeRow {SettingDropdown(tr("appearance_label"),listOf("跟随系统","浅色","深色").map {it to it},settings.appearance,{update(settings.copy(appearance=it))},!busy,"appearanceSelector")}
            if(settings.style==AppStyle.MATERIAL) {
                row {Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(tr("dynamic_color"),Modifier.weight(1f))
                    AppSwitch(settings.dynamicColor,{update(settings.copy(dynamicColor=it))},enabled=!busy,
                        modifier=Modifier.testTag("dynamicColorSwitch").semantics {contentDescription=tr("dynamic_color")})
                }}
                if(!settings.dynamicColor || android.os.Build.VERSION.SDK_INT<31) row {
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(tr("theme_color"),style=MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            ThemeColor.entries.forEach {color ->
                                val chosen=settings.themeColor==color.name
                                val seed=Color(color.argb)
                                AppIconButton({update(settings.copy(themeColor=color.name))},enabled=!busy,
                                    modifier=Modifier.testTag("themeColor-${color.name}").semantics {selected=chosen;contentDescription=tr(color.labelKey)}) {
                                    Box(Modifier.size(32.dp).background(seed,CircleShape).then(if(chosen) Modifier.border(2.dp,MaterialTheme.colorScheme.onSurface,CircleShape) else Modifier),contentAlignment=Alignment.Center) {
                                        if(chosen) Icon(Icons.Outlined.Check,null,Modifier.size(20.dp),tint=if(seed.luminance()>.4f) Color.Black else Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if(settings.style==AppStyle.GLASS) {
                row {Row(verticalAlignment=Alignment.CenterVertically) {Text(tr("glass_effects"),Modifier.weight(1f));AppSwitch(settings.effects,{update(settings.copy(effects=it))},enabled=!busy,modifier=Modifier.testTag("glassEffectsSwitch").semantics {contentDescription=tr("glass_effects")})}}
                row {Column {
                    var blur by remember(settings.blur) {mutableFloatStateOf(settings.blur)}
                    Text(tr("blur_strength",blur.toInt()))
                    AppSlider(blur,{blur=it},valueRange=0f..24f,steps=23,onValueChangeFinished={update(settings.copy(blur=blur))},enabled=settings.effects&&!busy,modifier=Modifier.testTag("blurSlider").semantics {contentDescription=tr("blur_strength",blur.toInt())})
                    Text(tr("glass_fallback_note"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }}
            }
        }
        SettingsSection(tr("multicurrency")) {
            nativeRow {SettingDropdown(tr("base_currency"),currencies.map {it to it},settings.base,{if(it!=settings.base) {if(state.entries.isEmpty()&&state.assets.isEmpty()) update(settings.copy(base=it)) else pendingBase=it}},!busy&&!state.refreshingAssets,"baseSelector")}
            row {Text(tr("base_revalue_note"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        }
        SettingsSection(tr("quote_service")) {row {Column(Modifier.animateContentSize(tween(280)),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().testTag("serviceFieldBounds")) {
            AppField(apiUrl,{apiUrl=it;connection=null;verifiedService=""},tr("service_address"),Modifier.testTag("apiUrl"),KeyboardOptions(keyboardType=KeyboardType.Uri))
            }
            AppField(apiToken,{apiToken=it;connection=null;verifiedService=""},tr("api_key"),Modifier.testTag("apiToken"),KeyboardOptions(keyboardType=KeyboardType.Password),secret=true)
            AppButton(tr("save_service"),{testService(save=true)},modifier=Modifier.fillMaxWidth().testTag("saveService"),enabled=!busy)
            AppSecondaryButton(onClick={testService(save=false)},modifier=Modifier.fillMaxWidth().testTag("testConnection"),enabled=!busy) {Text(tr("test_connection"))}
            connection?.let {Text(tr.quote(it),style=MaterialTheme.typography.bodySmall)}
            Text(tr("service_note"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }}
        }
        Column {
        SettingsReveal(serviceDraft.quoteServiceVerified) {
        SettingsSection(tr("automatic_quotes")) {
            if(settings.style==AppStyle.MIUIX) nativeRow {
                top.yukonga.miuix.kmp.preference.SwitchPreference(checked=settings.refreshOnOpen,
                    onCheckedChange={update(settings.copy(refreshOnOpen=it))},title=tr("refresh_on_open"),
                    enabled=!busy,modifier=Modifier.testTag("refreshOnOpenSwitch"))
            } else row {Row(verticalAlignment=Alignment.CenterVertically) {
                Text(tr("refresh_on_open"),Modifier.weight(1f))
                AppSwitch(settings.refreshOnOpen,{update(settings.copy(refreshOnOpen=it))},enabled=!busy,
                    modifier=Modifier.testTag("refreshOnOpenSwitch").semantics {contentDescription=tr("refresh_on_open")})
            }}
            nativeRow {SettingDropdown(tr("refresh_interval"),listOf(0,15,30,60).map {it to if(it==0) tr("refresh_off") else tr("refresh_minutes",it)},settings.refreshMinutes,{update(settings.copy(refreshMinutes=it))},!busy,"refreshIntervalSelector")}
            row {Column {
                Text(tr("automatic_quotes_note"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(settings.refreshMinutes>0) Text(tr("refresh_budget",AutoQuotePolicy.requestsPerRefresh(state.assets,settings.base),AutoQuotePolicy.intervalMinutes(settings,state.assets)),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }}
        }
        }
        Column(verticalArrangement=Arrangement.spacedBy(16.dp)) {
        if(settings.style==AppStyle.MIUIX) top.yukonga.miuix.kmp.basic.Card(Modifier.fillMaxWidth()) {
            top.yukonga.miuix.kmp.preference.ArrowPreference(title=tr("about"),
                endActions={top.yukonga.miuix.kmp.basic.Text("V${com.qianzong.app.BuildConfig.VERSION_NAME}")},
                enabled=!busy,onClick=onAbout,modifier=Modifier.testTag("openAbout"))
        } else AppCard(modifier=Modifier.testTag("openAbout"),onClick=if(busy) null else onAbout) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(tr("about"),Modifier.weight(1f));Text("V${com.qianzong.app.BuildConfig.VERSION_NAME}",style=MaterialTheme.typography.bodySmall)
                Icon(Icons.Outlined.ChevronRight,null,Modifier.padding(start=8.dp))
            }
        }
        }
        }
        if(error!=null) Text(tr.error(error!!),color=MaterialTheme.colorScheme.error)
    }
    if(discard) Confirm(tr("discard_title"),tr("discard_service_body"),{discard=false},{discard=false;exit.request(onClose)})
    pendingBase?.let {base -> Confirm(tr("base_change_title",base),tr("base_change_body",settings.base,base),{pendingBase=null},{pendingBase=null;update(settings.copy(base=base))})}
}

@Composable internal fun ExchangeRateControl(settings:Settings,currency:String,value:String,enabled:Boolean,tag:String,onValue:(String)->Unit) {
    val tr=LocalStrings.current
    var fetching by remember(currency,settings.base) {mutableStateOf(false)}
    var info by remember(currency,settings.base) {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    val currentCurrency by rememberUpdatedState(currency)
    val currentOnValue by rememberUpdatedState(onValue)
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
    val pairLabel=tr("rate_pair_label",currency,settings.base)
    Text(pairLabel,Modifier.testTag("ratePairLabel"),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    CompactFormRow({modifier->AppField(value,onValue,"",modifier.heightIn(min=56.dp).testTag(tag).semantics {contentDescription=pairLabel},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))},
        {modifier->AppSecondaryButton(modifier=modifier.heightIn(min=56.dp).testTag("fetchRate"),onClick={
        val requested=currency;fetching=true
        scope.launch {
            runCatching {QuoteClient(settings).freshFx(requested,settings.base)}.onSuccess {if(currentCurrency==requested) {currentOnValue(it.value);info=it.info}}.onFailure {if(currentCurrency==requested) info=tr.error(it)}
            if(currentCurrency==requested) fetching=false
        }
    },enabled=enabled&&!fetching) {Text(if(fetching) tr("fetch_rate_busy_short") else tr("fetch_rate_short"),Modifier.testTag("fetchRateLabel"),maxLines=1,softWrap=false)}},firstWeight=1.4f)
    info?.let {Text(tr.quote(it),style=MaterialTheme.typography.bodySmall)}
    }
}
