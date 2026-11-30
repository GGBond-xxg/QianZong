package com.qianzong.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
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
    if(id=="new") {LoanCreateEditor(state.settings,vm,onClose);return}
    if(loan==null) {LaunchedEffect(id) {onClose()};return}
    val events=state.loanEvents.filter {it.loanId==id}
    val remaining=loanOutstanding(events)
    if(action!=null) {LoanActionEditor(loan,remaining,action!!,vm) {action=null};return}
    var deleting by remember {mutableStateOf(false)}
    var confirmDelete by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    val exit=remember {PageExitHandle()}
    EditorWindow(loan.name,deleting,onClose,exitHandle=exit) {
        HeroCard {
            Text(tr(if(loan.borrowed) "loan_borrowed" else "loan_lent"),color=heroTextColor())
            Text(money(remaining,loan.currency),style=MaterialTheme.typography.headlineMedium,color=heroTextColor(),fontWeight=FontWeight.Bold)
            if(remaining==0L) Text(tr("loan_settled"),color=heroTextColor())
        }
        Text(tr("loan_started",loanDate(loan.time)),color=MaterialTheme.colorScheme.onSurfaceVariant)
        Text(tr("loan_repaid_total",money(NativeCore.total(events.filter {it.repayment}.map {it.principal}),loan.currency)))
        Text(tr("loan_interest_total",money(NativeCore.total(events.map {it.interest}),loan.currency)))
        Text(tr("loan_independent_note"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(loan.photo.isNotBlank()) AsyncImage(File(context.filesDir,"receipts/${loan.photo}"),tr("receipt_image"),Modifier.fillMaxWidth().height(220.dp))
        AppButton(tr("loan_repay"),{action="repay"},Modifier.fillMaxWidth().testTag("repayLoan"),enabled=remaining>0)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            AppSecondaryButton({action="append"},Modifier.weight(1f).testTag("appendLoan")) {Text(tr("loan_append"))}
            AppSecondaryButton({action="settle"},Modifier.weight(1f).testTag("settleLoan"),enabled=remaining>0) {Text(tr("loan_settle"))}
        }
        Text(tr("loan_history"),style=MaterialTheme.typography.titleMedium)
        Column(verticalArrangement=Arrangement.spacedBy(if(LocalAppStyle.current==AppStyle.MATERIAL) 3.dp else 12.dp)) {
            events.forEachIndexed {index,event -> ListPanel(index,events.size) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(tr(if(event.repayment) "loan_repay" else "loan_append"),Modifier.weight(1f))
                    Text(money(event.principal,loan.currency),fontWeight=FontWeight.SemiBold)
                }
                if(event.interest>0) Text(tr("loan_interest_value",money(event.interest,loan.currency)),color=MaterialTheme.colorScheme.onSurfaceVariant)
                Text(loanDate(event.time),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }}
        }
        error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        AppTextButton({confirmDelete=true},enabled=!deleting) {Text(tr("delete_loan"),color=MaterialTheme.colorScheme.error)}
    }
    if(confirmDelete) Confirm(tr("delete_loan"),tr("delete_loan_body"),{confirmDelete=false}) {
        confirmDelete=false;deleting=true
        scope.launch {
            try {vm.deleteLoan(id);exit.request(onClose)} catch(e:CancellationException) {throw e} catch(e:Exception) {error=tr.error(e)} finally {deleting=false}
        }
    }
}

@Composable private fun LoanCreateEditor(settings:Settings,vm:LedgerViewModel,onClose:()->Unit) {
    val tr=LocalStrings.current
    var name by rememberSaveable {mutableStateOf("")}
    var borrowed by rememberSaveable {mutableStateOf(true)}
    var currency by rememberSaveable {mutableStateOf(settings.base)}
    var amount by rememberSaveable {mutableStateOf("")}
    val initialTime=rememberSaveable {System.currentTimeMillis()}
    var time by rememberSaveable {mutableLongStateOf(initialTime)}
    var photo by rememberSaveable {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    var discard by remember {mutableStateOf(false)}
    val dirty=name.isNotBlank() || amount.isNotBlank() || photo.isNotBlank() || time!=initialTime
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val exit=remember {PageExitHandle()}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {uri->if(uri!=null) {
        busy=true;scope.launch {try {photo=vm.importPhoto(uri)} catch(e:CancellationException) {throw e} catch(e:Exception) {error=tr.error(e)} finally {busy=false}}
    }}
    EditorWindow(tr("add_loan"),busy,{if(dirty) discard=true else onClose()},dirty,exit) {
        FullWidthChoices(listOf("borrow" to tr("loan_borrow"),"lend" to tr("loan_lend")),if(borrowed) "borrow" else "lend") {borrowed=it=="borrow"}
        AppField(name,{name=it.take(80)},tr("loan_name"),Modifier.testTag("loanName"))
        AppField(amount,{amount=it},tr("loan_principal"),Modifier.testTag("loanAmount"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
        Picker(tr("entry_currency"),currencies,currency,{currency=it},tag="loanCurrency")
        DateTimeControls(time,{time=it})
        AppSecondaryButton({picker.launch("image/*")},Modifier.fillMaxWidth(),enabled=!busy) {Text(if(photo.isBlank()) tr("add_receipt") else tr("replace_receipt"))}
        if(photo.isNotBlank()) {
            AsyncImage(File(context.filesDir,"receipts/$photo"),tr("receipt_image"),Modifier.fillMaxWidth().height(220.dp))
            AppTextButton({photo=""}) {Text(tr("remove_receipt"))}
        }
        Text(tr("loan_independent_note"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        AppButton(tr("save_loan"),{
            busy=true;error=null
            scope.launch {
                try {vm.createLoan(Loan(name=name.trim(),borrowed=borrowed,currency=currency,time=time,photo=photo),NativeCore.amount(amount,decimals(currency)));exit.request(onClose)}
                catch(e:CancellationException) {throw e} catch(e:Exception) {error=tr.error(e)} finally {busy=false}
            }
        },Modifier.fillMaxWidth().testTag("saveLoan"),enabled=!busy)
    }
    if(discard) Confirm(tr("discard_title"),tr("discard_entry_body"),{discard=false},{exit.request(onClose)})
}

@Composable private fun LoanActionEditor(loan:Loan,remaining:Long,action:String,vm:LedgerViewModel,onClose:()->Unit) {
    val tr=LocalStrings.current
    val repayment=action!="append"
    val settle=action=="settle"
    val title=tr(if(settle) "loan_settle" else if(repayment) "loan_repay" else "loan_append")
    var amount by rememberSaveable {mutableStateOf("")}
    var hasInterest by rememberSaveable {mutableStateOf(false)}
    var interest by rememberSaveable {mutableStateOf("")}
    var time by rememberSaveable {mutableLongStateOf(System.currentTimeMillis())}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    var discard by remember {mutableStateOf(false)}
    var confirm by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val exit=remember {PageExitHandle()}
    val dirty=amount.isNotBlank() || interest.isNotBlank() || hasInterest
    fun save() {
        busy=true;error=null
        scope.launch {
            try {
                val principal=if(settle) remaining else NativeCore.amount(amount,decimals(loan.currency))
                val fee=if(repayment && hasInterest) nonnegativeAmount(interest,loan.currency) else 0L
                vm.recordLoanEvent(LoanEvent(loanId=loan.id,repayment=repayment,principal=principal,interest=fee,time=time),settle)
                exit.request(onClose)
            } catch(e:CancellationException) {throw e} catch(e:Exception) {error=tr.error(e)} finally {busy=false}
        }
    }
    EditorWindow(title,busy,{if(dirty) discard=true else onClose()},dirty,exit) {
        Text(loan.name,style=MaterialTheme.typography.titleLarge)
        Text(tr("loan_remaining",money(remaining,loan.currency)))
        if(!settle) AppField(amount,{amount=it},tr("loan_principal"),Modifier.testTag("loanActionAmount"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
        if(repayment) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(tr("loan_has_interest"),Modifier.weight(1f))
                AppSwitch(hasInterest,{hasInterest=it},modifier=Modifier.testTag("loanInterestSwitch"))
            }
            if(hasInterest) AppField(interest,{interest=it},tr("loan_interest"),Modifier.testTag("loanInterest"),KeyboardOptions(keyboardType=KeyboardType.Decimal))
            val total=runCatching {Math.addExact(if(settle) remaining else NativeCore.amount(amount,decimals(loan.currency)),if(hasInterest) nonnegativeAmount(interest,loan.currency) else 0L)}.getOrNull()
            if(total!=null) Text(tr("loan_payment_total",money(total,loan.currency)),color=MaterialTheme.colorScheme.primary)
        }
        DateTimeControls(time,{time=it})
        error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        AppButton(title,{if(settle) confirm=true else save()},Modifier.fillMaxWidth().testTag("saveLoanAction"),enabled=!busy)
    }
    if(confirm) Confirm(title,tr("loan_settle_confirm",money(remaining,loan.currency),if(hasInterest) interest else "0"),{confirm=false},{confirm=false;save()})
    if(discard) Confirm(tr("discard_title"),tr("discard_entry_body"),{discard=false},{exit.request(onClose)})
}
private fun loanDate(time:Long)=Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
