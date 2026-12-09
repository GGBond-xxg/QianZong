package com.qianzong.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.qianzong.app.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable fun LoanPage(id:String,state:LedgerState,vm:LedgerViewModel,onClose:()->Unit) {
    val tr=LocalStrings.current
    val loan=state.loans.find {it.id==id}
    var action by rememberSaveable(id) {mutableStateOf<String?>(null)}
    if(id=="new") {LoanCreateEditor(state,vm,onClose);return}
    if(loan==null) {LaunchedEffect(id) {onClose()};return}
    val events=state.loanEvents.filter {it.loanId==id}
    val remaining=loanOutstanding(events)
    var deleting by remember {mutableStateOf(false)}
    var confirmDelete by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    val exit=remember {PageExitHandle()}
    Box {
    PageLayer(active=action==null) {
    EditorWindow(loan.name,deleting,onClose,exitHandle=exit) {
        HeroCard(compact=true) {
            Text(tr(if(loan.borrowed) "loan_borrowed" else "loan_lent"),color=heroTextColor())
            Text(money(remaining,loan.currency),style=MaterialTheme.typography.headlineMedium,color=heroTextColor(),fontWeight=FontWeight.Bold)
            if(remaining==0L) Text(tr("loan_settled"),color=heroTextColor())
        }
        Text(tr("loan_started",loanDate(loan.time)),color=MaterialTheme.colorScheme.onSurfaceVariant)
        CompactFormRow({Text(tr("loan_repaid_total",money(NativeCore.total(events.filter {it.repayment}.map {it.principal}),loan.currency)),it)},
            {Text(tr("loan_interest_total",money(NativeCore.total(events.map {it.interest}),loan.currency)),it)})
        if(loan.photo.isNotBlank() && events.none {it.photo==loan.photo}) LoanReceipt(loan.photo)
        AppButton(tr(if(loan.borrowed) "loan_repay" else "loan_collect"),{action="repay"},Modifier.fillMaxWidth().testTag("repayLoan"),enabled=remaining>0)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            AppSecondaryButton({action="append"},Modifier.weight(1f).testTag("appendLoan")) {Text(tr("loan_append"))}
            AppSecondaryButton({action="settle"},Modifier.weight(1f).testTag("settleLoan"),enabled=remaining>0) {Text(tr("loan_settle"))}
        }
        Text(tr("loan_history"),style=MaterialTheme.typography.titleMedium)
        Column(verticalArrangement=Arrangement.spacedBy(if(LocalAppStyle.current==AppStyle.MATERIAL) 3.dp else 12.dp)) {
            events.forEachIndexed {index,event -> ListPanel(index,events.size) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(tr(if(event.repayment) {if(loan.borrowed) "loan_repay" else "loan_collect"} else if(index==events.lastIndex) {if(loan.borrowed) "loan_borrow" else "loan_lend"} else "loan_append"),Modifier.weight(1f))
                    Text(money(event.principal,loan.currency),fontWeight=FontWeight.SemiBold)
                }
                if(event.interest>0) Text(tr("loan_interest_value",money(event.interest,loan.currency)),color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(event.note.isNotBlank()) Text(event.note,Modifier.testTag("loanEventNote-${event.id}"))
                if(event.cashAccountId.isNotBlank()) {
                    val account=state.assets.find {it.id==event.cashAccountId}
                    Text(tr(if(loanCashDelta(loan,event)>0) "loan_cash_received" else "loan_cash_paid",account?.name?:event.cashAccountId,money(Math.addExact(event.principal,event.interest),loan.currency)),style=MaterialTheme.typography.bodySmall)
                }
                if(event.photo.isNotBlank()) LoanReceipt(event.photo)
                Text(loanDate(event.time),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }}
        }
        error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        FormHelp(tr("loan_independent_note"))
        AppTextButton({confirmDelete=true},enabled=!deleting) {Text(tr("delete_loan"),color=MaterialTheme.colorScheme.error)}
    }
    }
    action?.let {currentAction->key(currentAction) {
        LoanActionEditor(loan,remaining,currentAction,state.assets,vm) {action=null}
    }}
    }
    if(confirmDelete) Confirm(tr("delete_loan"),tr("delete_loan_body"),{confirmDelete=false}) {
        confirmDelete=false;deleting=true
        scope.launch {
            try {vm.deleteLoan(id);exit.request(onClose)} catch(e:CancellationException) {throw e} catch(e:Exception) {error=tr.error(e)} finally {deleting=false}
        }
    }
}

@Composable private fun LoanCreateEditor(state:LedgerState,vm:LedgerViewModel,onClose:()->Unit) {
    val settings=state.settings
    val tr=LocalStrings.current
    var name by rememberSaveable {mutableStateOf("")}
    var borrowed by rememberSaveable {mutableStateOf(true)}
    var currency by rememberSaveable {mutableStateOf(settings.base)}
    var amount by rememberSaveable {mutableStateOf("")}
    val initialTime=rememberSaveable {System.currentTimeMillis()}
    var time by rememberSaveable {mutableLongStateOf(initialTime)}
    var photo by rememberSaveable {mutableStateOf("")}
    var note by rememberSaveable {mutableStateOf("")}
    var cashId by rememberSaveable {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    var discard by remember {mutableStateOf(false)}
    val dirty=name.isNotBlank() || amount.isNotBlank() || photo.isNotBlank() || note.isNotBlank() || cashId.isNotBlank() || !borrowed || currency!=settings.base || time!=initialTime
    val scope=rememberCoroutineScope()
    val exit=remember {PageExitHandle()}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {uri->if(uri!=null) {
        busy=true;scope.launch {try {photo=vm.importPhoto(uri)} catch(e:CancellationException) {throw e} catch(e:Exception) {error=tr.error(e)} finally {busy=false}}
    }}
    EditorWindow(tr("add_loan"),busy,{if(dirty) discard=true else onClose()},dirty,exit) {
        FullWidthChoices(listOf("borrow" to tr("loan_borrow"),"lend" to tr("loan_lend")),if(borrowed) "borrow" else "lend") {borrowed=it=="borrow"}
        AppField(name,{name=it.take(80)},tr("loan_name"),Modifier.testTag("loanName"))
        CompactFormRow({AppField(amount,{amount=it},tr("loan_principal"),it.testTag("loanAmount"),KeyboardOptions(keyboardType=KeyboardType.Decimal))},
            {modifier->Box(modifier) {Picker(tr("entry_currency"),currencies,currency,{currency=it;cashId=""},tag="loanCurrency")}})
        LoanCashAccount(state.assets,currency,cashId,{cashId=it},borrowed,runCatching {NativeCore.amount(amount,decimals(currency))}.getOrNull(),!busy)
        DateTimeControls(time,{time=it},compact=true)
        AppField(note,{note=it.take(1000)},tr("note_optional"),Modifier.testTag("loanNote"),singleLine=false)
        AppSecondaryButton({picker.launch("image/*")},Modifier.fillMaxWidth().testTag("loanAddReceipt"),enabled=!busy) {Text(if(photo.isBlank()) tr("add_receipt") else tr("replace_receipt"))}
        if(photo.isNotBlank()) {
            LoanReceipt(photo)
            AppTextButton({photo=""},enabled=!busy) {Text(tr("remove_receipt"))}
        }
        FormHelp(tr("loan_independent_note")+"\n"+tr("loan_cash_hint",currency))
        error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        AppButton(tr("save_loan"),saveLoan@{
            if(busy) return@saveLoan
            busy=true;error=null
            scope.launch {
                try {vm.createLoan(Loan(name=name.trim(),borrowed=borrowed,currency=currency,time=time,photo=photo,note=note.trim()),NativeCore.amount(amount,decimals(currency)),cashId);exit.request(onClose)}
                catch(e:CancellationException) {throw e} catch(e:Exception) {error=tr.error(e)} finally {busy=false}
            }
        },Modifier.fillMaxWidth().testTag("saveLoan"),enabled=!busy)
    }
    if(discard) Confirm(tr("discard_title"),tr("discard_entry_body"),{discard=false},{exit.request(onClose)})
}

@Composable private fun LoanActionEditor(loan:Loan,remaining:Long,action:String,assets:List<Asset>,vm:LedgerViewModel,onClose:()->Unit) {
    val tr=LocalStrings.current
    val repayment=action!="append"
    val settle=action=="settle"
    val title=tr(if(settle) "loan_settle" else if(repayment) {if(loan.borrowed) "loan_repay" else "loan_collect"} else "loan_append")
    var amount by rememberSaveable {mutableStateOf("")}
    var hasInterest by rememberSaveable {mutableStateOf(false)}
    var interest by rememberSaveable {mutableStateOf("")}
    val initialTime=rememberSaveable {System.currentTimeMillis()}
    var time by rememberSaveable {mutableLongStateOf(initialTime)}
    var note by rememberSaveable {mutableStateOf("")}
    var photo by rememberSaveable {mutableStateOf("")}
    var cashId by rememberSaveable {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    var discard by remember {mutableStateOf(false)}
    var confirm by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val exit=remember {PageExitHandle()}
    val dirty=amount.isNotBlank() || interest.isNotBlank() || hasInterest || note.isNotBlank() || photo.isNotBlank() || cashId.isNotBlank() || time!=initialTime
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {uri->if(uri!=null) {
        busy=true;scope.launch {try {photo=vm.importPhoto(uri)} catch(e:CancellationException) {throw e} catch(e:Exception) {error=tr.error(e)} finally {busy=false}}
    }}
    fun save() {
        if(busy) return
        busy=true;error=null
        scope.launch {
            try {
                val principal=if(settle) remaining else NativeCore.amount(amount,decimals(loan.currency))
                val fee=if(repayment && hasInterest) nonnegativeAmount(interest,loan.currency) else 0L
                vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=repayment,principal=principal,interest=fee,time=time,note=note.trim(),photo=photo,cashAccountId=cashId),settle)
                exit.request(onClose)
            } catch(e:CancellationException) {throw e} catch(e:Exception) {error=tr.error(e)} finally {busy=false}
        }
    }
    EditorWindow(title,busy,{if(dirty) discard=true else onClose()},dirty,exit) {
        Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(loan.name,style=MaterialTheme.typography.titleMedium)
            Text(tr("loan_remaining",money(remaining,loan.currency)),style=MaterialTheme.typography.bodySmall)
        }
        if(repayment) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(tr("loan_has_interest"),Modifier.weight(1f))
                AppSwitch(hasInterest,{hasInterest=it},modifier=Modifier.testTag("loanInterestSwitch"))
            }
        }
        if(!settle && repayment && hasInterest) CompactFormRow(
            {AppField(amount,{amount=it},tr("loan_principal"),it.testTag("loanActionAmount"),KeyboardOptions(keyboardType=KeyboardType.Decimal))},
            {AppField(interest,{interest=it},tr("loan_interest"),it.testTag("loanInterest"),KeyboardOptions(keyboardType=KeyboardType.Decimal))})
        else {
            if(!settle) AppField(amount,{amount=it},tr("loan_principal"),Modifier.testTag("loanActionAmount"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
            if(repayment && hasInterest) AppField(interest,{interest=it},tr("loan_interest"),Modifier.testTag("loanInterest"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
        }
        val payment=runCatching {Math.addExact(if(settle) remaining else NativeCore.amount(amount,decimals(loan.currency)),if(repayment && hasInterest) nonnegativeAmount(interest,loan.currency) else 0L)}.getOrNull()
        if(repayment && payment!=null) Text(tr("loan_payment_total",money(payment,loan.currency)),color=MaterialTheme.colorScheme.primary)
        LoanCashAccount(assets,loan.currency,cashId,{cashId=it},loan.borrowed!=repayment,payment,!busy)
        DateTimeControls(time,{time=it},compact=true)
        AppField(note,{note=it.take(1000)},tr("note_optional"),Modifier.testTag("loanNote"),singleLine=false)
        AppSecondaryButton({picker.launch("image/*")},Modifier.fillMaxWidth().testTag("loanAddReceipt"),enabled=!busy) {Text(tr(if(photo.isBlank()) "add_receipt" else "replace_receipt"))}
        if(photo.isNotBlank()) {
            LoanReceipt(photo)
            AppTextButton({photo=""},enabled=!busy) {Text(tr("remove_receipt"))}
        }
        error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        FormHelp(tr("loan_cash_hint",loan.currency))
        AppButton(title,{if(settle) confirm=true else save()},Modifier.fillMaxWidth().testTag("saveLoanAction"),enabled=!busy)
    }
    if(confirm) Confirm(title,tr("loan_settle_confirm",money(remaining,loan.currency),if(hasInterest) interest else "0"),{confirm=false},{confirm=false;save()})
    if(discard) Confirm(tr("discard_title"),tr("discard_entry_body"),{discard=false},{exit.request(onClose)})
}
@Composable private fun LoanCashAccount(assets:List<Asset>,currency:String,selected:String,onSelect:(String)->Unit,incoming:Boolean,amount:Long?,enabled:Boolean) {
    val tr=LocalStrings.current
    val accounts=assets.filter {it.kind==AssetKind.CASH && it.currency==currency}
    val account=accounts.find {it.id==selected}
    var open by remember {mutableStateOf(false)}
    val options=listOf("" to tr("loan_cash_none"))+accounts.map {it.id to "${it.name} · ${money(it.amount,it.currency)}"}
    Box {
        AppSecondaryButton({open=true},Modifier.fillMaxWidth().testTag("loanCashAccount"),enabled=enabled) {
            Text(tr(if(incoming) "loan_cash_in" else "loan_cash_out")+" · "+(options.find {it.first==selected}?.second?:tr("loan_cash_none")))
        }
        AppOptionsMenu(open,{open=false},options,selected,{open=false;onSelect(it)})
    }
    if(account!=null && amount!=null) {
        val after=runCatching {Math.addExact(account.amount,if(incoming) amount else -amount)}.getOrNull()
        if(after!=null) Text(tr("loan_balance_after",money(after,currency)),Modifier.testTag("loanBalanceAfter"),color=if(after<0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    }
}

@Composable private fun LoanReceipt(photo:String) {
    val tr=LocalStrings.current
    val context=LocalContext.current
    var expanded by remember(photo) {mutableStateOf(false)}
    val file=File(context.filesDir,"receipts/$photo")
    AsyncImage(file,tr("receipt_image"),Modifier.fillMaxWidth().height(220.dp).clickable {expanded=true}.testTag("loanReceipt"))
    if(expanded) AppModal(true,tr("receipt_image"),{expanded=false}) {
        AsyncImage(file,tr("receipt_image"),Modifier.fillMaxWidth().heightIn(min=220.dp,max=520.dp))
        AppButton(tr("close"),{expanded=false},Modifier.fillMaxWidth().testTag("closeLoanReceipt"))
    }
}
private fun loanDate(time:Long)=Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
