package com.qianzong.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.qianzong.app.data.*
import java.util.UUID

class TransferAccountDrafts {
    val accounts=mutableStateListOf<Asset>()
    companion object {
        val Saver=listSaver<TransferAccountDrafts,String>(save={drafts->drafts.accounts.flatMap {
            listOf(it.id,it.name,it.currency,it.amount.toString())
        }},restore={values->TransferAccountDrafts().apply {values.chunked(4).forEach {
            accounts.add(Asset(id=it[0],name=it[1],currency=it[2],amount=it[3].toLong(),category="其他资产",kind=AssetKind.CASH,rate=0,baseAmount=0))
        }}})
    }
}

@Composable fun CashTransferFields(assets:List<Asset>,source:String,target:String,amount:String,received:String,enabled:Boolean,
    defaultCurrency:String,onCreate:(Asset,Boolean)->Unit,
    onSource:(String)->Unit,onTarget:(String)->Unit,onAmount:(String)->Unit,onReceived:(String)->Unit) {
    val tr=LocalStrings.current
    val accounts=assets.filter {it.kind==AssetKind.CASH}
    var adding by rememberSaveable {mutableStateOf<String?>(null)}
    TransferAccountPicker(tr("transfer_from"),accounts,source,"transferSource",enabled,onSource) {adding="source"}
    TransferAccountPicker(tr("transfer_to"),accounts.filterNot {it.id==source},target,"transferTarget",enabled,onTarget) {adding="target"}
    val from=accounts.find {it.id==source};val to=accounts.find {it.id==target}
    if(from!=null && to!=null && from.currency!=to.currency) {
        CompactFormRow({AppField(amount,onAmount,tr("transfer_amount",from.currency),it.testTag("amount"),KeyboardOptions(keyboardType=KeyboardType.Decimal))},
            {AppField(received,onReceived,tr("transfer_received",to.currency),it.testTag("transferReceived"),KeyboardOptions(keyboardType=KeyboardType.Decimal))})
    } else AppField(amount,onAmount,tr("transfer_amount",from?.currency?:"—"),Modifier.testTag("amount"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
    FormHelp(tr("transfer_note"))
    if(adding!=null) NewTransferAccount(defaultCurrency,{adding=null}) {account->onCreate(account,adding=="source");adding=null}
}

@Composable private fun TransferAccountPicker(label:String,accounts:List<Asset>,selected:String,tag:String,enabled:Boolean,onSelect:(String)->Unit,onNew:()->Unit) {
    var open by remember {mutableStateOf(false)}
    val options=accounts.map {it.id to "${decimal(it.amount,decimals(it.currency))} ${it.currency} ${it.name}"}
    val account=accounts.find {it.id==selected}
    Box {
        AppSecondaryButton({open=true},Modifier.fillMaxWidth().heightIn(min=52.dp).testTag(tag),enabled) {
            Column(Modifier.weight(1f).padding(vertical=4.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text("$label · ${account?.name?:LocalStrings.current("choose_account")}",style=MaterialTheme.typography.bodySmall,
                    maxLines=1,overflow=TextOverflow.Ellipsis)
                if(account!=null) AssetAmount(account.amount,account.currency,large=false,align=TextAlign.Start)
            }
            Spacer(Modifier.width(12.dp))
            Icon(Icons.Outlined.ExpandMore,null)
        }
        AppOptionsMenu(open,{open=false},options,selected,{open=false;onSelect(it)},
            extraLabel=LocalStrings.current("trade_new_cash"),onExtra={open=false;onNew()},itemContent={id->
                accounts.find {it.id==id}?.let {TransferAccountOption(it)}
            })
    }
}

@Composable private fun TransferAccountOption(account:Asset) {
    BasicText(buildAnnotatedString {
        append(decimal(account.amount,decimals(account.currency)))
        withStyle(SpanStyle(fontSize=.75.em,fontWeight=FontWeight.Normal)) {append(" ${account.currency} ${account.name}")}
    },Modifier.fillMaxWidth(),maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis,
        autoSize=TextAutoSize.StepBased(minFontSize=14.sp,maxFontSize=16.sp,stepSize=1.sp),
        style=MaterialTheme.typography.bodyMedium.copy(fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.onSurface))
}

@Composable private fun NewTransferAccount(defaultCurrency:String,onDismiss:()->Unit,onCreate:(Asset)->Unit) {
    val tr=LocalStrings.current
    var name by rememberSaveable {mutableStateOf("")}
    var currency by rememberSaveable {mutableStateOf(defaultCurrency)}
    var balance by rememberSaveable {mutableStateOf("0")}
    var error by rememberSaveable {mutableStateOf<String?>(null)}
    AppModal(true,tr("trade_new_cash"),onDismiss) {
        AppField(name,{name=it.take(80)},tr("cash_account_name"),Modifier.testTag("transferNewName"))
        Picker(tr("cash_account_currency"),currencies,currency,{currency=it},tag="transferNewCurrency")
        AppField(balance,{balance=it},tr("trade_opening_balance",currency),Modifier.testTag("transferNewBalance"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
        if(error!=null) Text(tr.error(error!!),color=MaterialTheme.colorScheme.error)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            AppSecondaryButton(onDismiss,Modifier.weight(1f)) {Text(tr("cancel"))}
            AppButton(tr("confirm"),{
                runCatching {
                    require(name.isNotBlank()) {"error_asset_name"}
                    Asset(id=UUID.randomUUID().toString(),name=name.trim(),currency=currency,amount=nonnegativeAmount(balance,currency),
                        category="其他资产",kind=AssetKind.CASH,rate=0,baseAmount=0)
                }.onSuccess(onCreate).onFailure {error=tr.error(it)}
            },Modifier.weight(1f).testTag("confirmTransferAccount"))
        }
    }
}
