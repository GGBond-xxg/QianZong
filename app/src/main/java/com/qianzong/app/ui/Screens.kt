@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.qianzong.app.ui

import androidx.compose.ui.platform.testTag

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qianzong.app.data.*
import com.qianzong.app.data.Period
import java.time.*
import java.time.format.DateTimeFormatter

@Composable fun pagePadding(): PaddingValues = PaddingValues(start=20.dp,end=20.dp,top=LocalPageTopPadding.current+8.dp,bottom=BottomDockDefaults.ContentClearance+WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
@Composable fun Choices(options:List<String>,selected:String,onSelect:(String)->Unit) {
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { options.forEach { option -> ChoiceChip(option,selected==option,{onSelect(option)}) } }
}
@Composable fun EmptyCard(title:String,subtitle:String,action:String?=null,onAction:()->Unit={}) {
    AppCard {
        Box(Modifier.size(52.dp).background(MaterialTheme.colorScheme.primaryContainer,CircleShape),contentAlignment=Alignment.Center) { Icon(Icons.Outlined.AutoAwesome,null,tint=MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.height(12.dp))
        Text(title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
        Text(subtitle,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(action!=null) AppButton(action,onAction,Modifier.padding(top=12.dp))
    }
}
@Composable fun SummaryCard(totals:Totals,base:String,label:String) {
    val tr=LocalStrings.current
    val heroColor=heroTextColor()
    HeroCard(compact=true) {
        Text(label,color=heroColor,style=MaterialTheme.typography.labelLarge)
        Text(money(totals.balance,base),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,color=heroColor)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) { Text(tr("income_arrow"),style=MaterialTheme.typography.labelSmall,color=heroColor); Text(money(totals.income,base),style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.SemiBold,color=heroColor) }
            Column(Modifier.weight(1f)) { Text(tr("expense_arrow"),style=MaterialTheme.typography.labelSmall,color=heroColor); Text(money(totals.expense,base),style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.SemiBold,color=heroColor) }
        }
    }
}
@Composable fun LedgerScreen(state:LedgerState,onEdit:(Entry)->Unit,onAdd:()->Unit,onDelete:suspend (Set<String>)->Unit,
    selectedDate:LocalDate?=null,selectedPeriod:Period=Period.DAY,onClearDate:()->Unit={},dateReset:Int=0) {
    val incomeTint=financialIncomeColor();val expenseTint=financialExpenseColor()
    val tr=LocalStrings.current
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf("全部") }
    var currency by rememberSaveable { mutableStateOf("所有币种") }
    var category by rememberSaveable { mutableStateOf("所有分类") }
    var from by rememberSaveable {mutableStateOf("")}
    var until by rememberSaveable {mutableStateOf("")}
    var handledDateReset by rememberSaveable {mutableIntStateOf(dateReset)}
    LaunchedEffect(selectedDate,dateReset) {
        if(selectedDate!=null || handledDateReset!=dateReset) {from="";until=""}
        handledDateReset=dateReset
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveable {mutableStateOf(listOf<String>())}
    var selectionMode by rememberSaveable {mutableStateOf(false)}
    var confirmDelete by rememberSaveable {mutableStateOf(false)}
    var deleting by remember {mutableStateOf(false)}
    var deleteError by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    val material=LocalAppStyle.current==AppStyle.MATERIAL
    BackHandler(LocalMainPageActive.current && selectionMode && !confirmDelete && !deleting) {selectedIds=emptyList();selectionMode=false;deleteError=null}
    val start=runCatching {LocalDate.parse(from)}.getOrNull()
    val end=runCatching {LocalDate.parse(until)}.getOrNull()
    val dateError=(from.isNotBlank() && start==null) || (until.isNotBlank() && end==null) || (start!=null && end!=null && end<start)
    val selectedRange=selectedDate?.let {periodRange(it,selectedPeriod)}
    val filtered=state.entries.filter { e ->
        val day=Instant.ofEpochMilli(e.time).atZone(ZoneId.systemDefault()).toLocalDate()
        (kind=="全部" || (!e.isTransfer && e.income==(kind=="收入"))) && (currency=="所有币种" || currency==e.currency) && (category=="所有分类" || category==e.category) && (e.note.contains(query,true)||(e.category.contains(query,true)||tr.label(e.category).contains(query,true))||e.currency.contains(query,true)) &&
            (if(selectedRange!=null) selectedRange.contains(e.time) else (start==null || day>=start) && (end==null || day<=end))
    }
    val month=periodRange(LocalDate.now(),Period.MONTH)
    val visibleIds=filtered.map {it.id}.toSet()
    LaunchedEffect(visibleIds) {
        selectedIds=selectedIds.filter {it in visibleIds}
        if(selectedIds.isEmpty()) confirmDelete=false
    }
    LazyColumn(modifier=Modifier.testTag("ledgerList"),state=rememberPageListState(),contentPadding=pagePadding(),verticalArrangement=Arrangement.spacedBy(if(material) 3.dp else 0.dp)) {
        item {
            val summary=totals(state.entries.filter {month.contains(it.time)})
            AppCard {
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(tr("month_balance" ,LocalDate.now().monthValue),Modifier.weight(1f).padding(end=12.dp),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(money(summary.balance,state.settings.base),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                }
                FlowRow(horizontalArrangement=Arrangement.spacedBy(20.dp)) {
                    Text(tr("income_amount" ,money(summary.income,state.settings.base)),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall,color=incomeTint)
                    Text(tr("expense_amount" ,money(summary.expense,state.settings.base)),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall,color=expenseTint)
                }
                }
            }
        }
        item { Row(Modifier.padding(top=16.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically) { Text(tr("entry_count" ,filtered.size),Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium); AppTextButton(onClick={expanded=!expanded}) { Text(if(expanded) tr("hide_filters") else tr("search_filters"),maxLines=1,overflow=TextOverflow.Ellipsis) } } }
        if(selectedDate!=null) item {Text(tr("selected_date",calendarRangeLabel(selectedDate,selectedPeriod)),Modifier.testTag("ledgerDateFilter").padding(bottom=8.dp),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)}
        if(expanded) item {
            AppCard {
                AppField(query,{query=it},tr("search_hint"))
                Choices(listOf("全部","支出","收入"),kind,{kind=it})
                Picker("",listOf("所有币种")+currencies,currency,{currency=it})
                Picker(tr("category"),(listOf("所有分类")+expenseCategories+incomeCategories+state.categories.map {it.id}+state.entries.map {it.category}).distinct(),category,{category=it},ellipsize=true)
                AppField(from,{from=it;onClearDate()},tr("filter_start"),Modifier.testTag("ledgerDateStart"))
                AppField(until,{until=it;onClearDate()},tr("filter_end"),Modifier.testTag("ledgerDateEnd"))
                if(dateError) Text(tr("error_date_range"),color=MaterialTheme.colorScheme.error)
                AppTextButton(onClick={currency="所有币种";category="所有分类";from="";until="";query="";kind="全部";onClearDate()}) {Text(tr("clear_filters"))}
            }
        }
        if(filtered.isEmpty()) item { EmptyCard(if(state.entries.isEmpty()) tr("empty_ledger_title") else tr("empty_filter_title"),if(state.entries.isEmpty()) tr("empty_ledger_body") else tr("empty_filter_body"),if(state.entries.isEmpty()) tr("add_entry") else null,onAdd) }
        if(selectionMode) item {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().testTag("selectionToolbar"),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                    Text(tr("selection_count",selectedIds.size),Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleSmall)
                    val allSelected=visibleIds.isNotEmpty() && selectedIds.toSet()==visibleIds
                    AppIconButton({selectedIds=if(allSelected) emptyList() else visibleIds.toList();deleteError=null},
                        enabled=!deleting && visibleIds.isNotEmpty(),modifier=Modifier.testTag("selectAll")) {
                        Icon(if(allSelected) Icons.Outlined.Deselect else Icons.Outlined.SelectAll,
                            tr(if(allSelected) "deselect_all" else "select_all"),Modifier.size(22.dp))
                    }
                    AppIconButton({state.entries.find {it.id==selectedIds.singleOrNull()}?.let(onEdit);selectedIds=emptyList();selectionMode=false},
                        enabled=!deleting && selectedIds.size==1,modifier=Modifier.testTag("editSelected")) {
                        Icon(Icons.Outlined.Edit,tr("edit"),Modifier.size(22.dp),
                            tint=MaterialTheme.colorScheme.onSurface.copy(alpha=if(!deleting && selectedIds.size==1) 1f else .38f))
                    }
                    AppIconButton({deleteError=null;confirmDelete=true},enabled=!deleting && selectedIds.isNotEmpty(),modifier=Modifier.testTag("deleteSelected")) {
                        Icon(Icons.Outlined.Delete,tr("delete_selected"),Modifier.size(22.dp),
                            tint=MaterialTheme.colorScheme.error.copy(alpha=if(!deleting && selectedIds.isNotEmpty()) 1f else .38f))
                    }
                    AppIconButton({selectedIds=emptyList();selectionMode=false;deleteError=null},enabled=!deleting,modifier=Modifier.testTag("exitSelection")) {
                        Icon(Icons.Outlined.Close,tr("clear_selection"),Modifier.size(22.dp))
                    }
                }
                if(deleting) AppLoadingIndicator()
                deleteError?.let {Text(it,color=MaterialTheme.colorScheme.error)}
            }
        }
        filtered.groupBy { Instant.ofEpochMilli(it.time).atZone(ZoneId.systemDefault()).toLocalDate() }.forEach { (date,rows) ->
            item(key="date$date") { Text(date.format(DateTimeFormatter.ofPattern(tr("ledger_date_pattern"),tr.locale)),modifier=Modifier.padding(top=20.dp,bottom=12.dp),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant) }
            itemsIndexed(rows,key={_,e->e.id}) {index,e->
                val toggle={if(!deleting) {selectionMode=true;selectedIds=if(e.id in selectedIds) selectedIds-e.id else selectedIds+e.id;deleteError=null}}
                val click={if(!deleting) {if(!selectionMode) onEdit(e) else toggle()}}
                if(material) {
                    GroupedLedgerRow(index,rows.size,e.id in selectedIds,onClick=click,onLongClick=toggle,
                        modifier=Modifier.animateItem(fadeInSpec=androidx.compose.animation.core.tween(180),placementSpec=androidx.compose.animation.core.tween(280))) {
                        EntryRowContent(e,state.settings.base,e.id in selectedIds)
                    }
                } else Box(Modifier.fillMaxWidth().joinedSurface(index,rows.size,e.id in selectedIds)
                    .semantics {selected=e.id in selectedIds}
                    .combinedClickable(role=Role.Button,onClick=click,onLongClick=toggle).padding(16.dp)) {
                    EntryRowContent(e,state.settings.base,e.id in selectedIds)
                }
            }
        }
    }
    if(confirmDelete && selectedIds.isNotEmpty()) Confirm(tr("delete_selected_title",selectedIds.size),tr("delete_selected_body"),{confirmDelete=false}) {
        val ids=selectedIds.toSet()
        confirmDelete=false
        deleting=true
        scope.launch {
            try {onDelete(ids);selectedIds=emptyList();selectionMode=false}
            catch(e:CancellationException) {throw e}
            catch(e:Exception) {deleteError=tr.error(e)}
            finally {deleting=false}
        }
    }
}
@Composable fun EntryRow(e:Entry,base:String,selected:Boolean,onClick:()->Unit,onLongClick:()->Unit) {
    val shape=RoundedCornerShape(24.dp)
    AppCard(modifier=Modifier.clip(shape)
        .then(if(selected) Modifier.border(2.dp,MaterialTheme.colorScheme.primary,shape) else Modifier)
        .semantics {this.selected=selected}
        .combinedClickable(role=Role.Button,onClick=onClick,onLongClick=onLongClick)) {EntryRowContent(e,base,selected)}
}
@Composable fun EntryRowContent(e:Entry,base:String,selected:Boolean=false) {
    val incomeTint=financialIncomeColor();val expenseTint=financialExpenseColor()
    val tr=LocalStrings.current
    val color=if(e.isTransfer) MaterialTheme.colorScheme.primary else if(e.income) incomeTint else expenseTint
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).background(color.copy(alpha=.12f),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center) { Icon(if(selected) Icons.Outlined.Check else if(e.isTransfer) Icons.Outlined.SwapHoriz else if(e.income) Icons.Outlined.SouthWest else Icons.Outlined.NorthEast,null,tint=color) }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(tr.label(e.category),fontWeight=FontWeight.SemiBold,maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis)
                Text(e.note.ifBlank {Instant.ofEpochMilli(e.time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))},style=MaterialTheme.typography.bodySmall,maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(e.photo.isNotEmpty()) Text(tr("receipt_badge"),style=MaterialTheme.typography.labelSmall,maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.End) {
                Text("${if(e.isTransfer) "" else if(e.income) "+" else "−"}${money(e.amount,e.currency)}",fontWeight=FontWeight.SemiBold,color=color,style=MaterialTheme.typography.bodyMedium,maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.End)
                if(e.isTransfer) Text("→ ${money(e.transferAmount,e.transferCurrency)}",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.End)
                else if(e.currency!=base) Text("≈ ${money(e.baseAmount,base)}",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.End)
            }
        }
}
@Composable fun StatisticsScreen(state:LedgerState,date:LocalDate=LocalDate.now(),period:Period=Period.MONTH) {
    val material=LocalAppStyle.current==AppStyle.MATERIAL
    val incomeTint=financialIncomeColor();val expenseTint=financialExpenseColor()
    val tr=LocalStrings.current
    val range=periodRange(date,period)
    val rows=state.entries.filter {range.contains(it.time) && !it.isTransfer}
    val summary=totals(rows)
    var kind by rememberSaveable { mutableStateOf("支出") }
    val categoryTotals=rows.filter {it.income==(kind=="收入")}.groupBy {it.category}.mapValues {NativeCore.total(it.value.map { e->e.baseAmount })}.toList().sortedByDescending {it.second}
    val total=if(kind=="收入") summary.income else summary.expense
    LazyColumn(modifier=Modifier.testTag("statisticsList"),state=rememberPageListState(),contentPadding=pagePadding(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { Text(when(period) {
            Period.MONTH -> YearMonth.from(date).toString()
            Period.YEAR -> date.year.toString()
            Period.DAY -> date.toString()
            Period.WEEK -> "${range.start} — ${range.end.minusDays(1)}"
        },Modifier.testTag("statisticsRange").semantics {contentDescription="${range.start} — ${range.end.minusDays(1)}"},
            style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant) }
        item { SummaryCard(summary,state.settings.base,tr("period_balance" ,period.label,rows.size)) }
        item { ListPanel(0,1) {
            Text(tr("trend_title"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
            Text(tr("chart_legend" ,state.settings.base),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            val buckets = when(period) { Period.YEAR -> (0..11).map { range.start.plusMonths(it.toLong()) }; Period.DAY -> listOf(range.start); else -> generateSequence(range.start) {it.plusDays(1)}.takeWhile {it<range.end}.toList() }
            val values=buckets.map { day -> totals(rows.filter { val d=Instant.ofEpochMilli(it.time).atZone(ZoneId.systemDefault()).toLocalDate(); if(period==Period.YEAR) d.month==day.month else d==day }) }
            val max=values.maxOfOrNull {maxOf(it.income,it.expense)}?.coerceAtLeast(1)?:1
            Canvas(Modifier.fillMaxWidth().height(88.dp)) {
                val slot=size.width/values.size
                values.forEachIndexed {i,t->
                    val a=(t.income.toDouble()/max*size.height).toFloat(); val b=(t.expense.toDouble()/max*size.height).toFloat()
                    drawRoundRect(incomeTint,Offset(i*slot+slot*.12f,size.height-a),Size(slot*.3f,a),androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                    drawRoundRect(expenseTint,Offset(i*slot+slot*.52f,size.height-b),Size(slot*.3f,b),androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {Text(if(period==Period.YEAR) tr("january") else range.start.toString(),style=MaterialTheme.typography.labelSmall); Text(if(period==Period.YEAR) tr("december") else range.end.minusDays(1).toString(),style=MaterialTheme.typography.labelSmall)}
        } }
        item { IncomeExpenseChoice(kind=="收入") {kind=if(it) "收入" else "支出"} }
        if(categoryTotals.isEmpty()) item {EmptyCard(tr("empty_period_title" ,period.label,kind),tr("empty_period_body"))}
        item {Column(verticalArrangement=Arrangement.spacedBy(if(material) 3.dp else 0.dp)) {
        categoryTotals.forEachIndexed { index,(name,value) -> ListPanel(index,categoryTotals.size) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {Text(tr.label(name));Text(money(value,state.settings.base),fontWeight=FontWeight.SemiBold)}
            val progress=if(total>0) value.toFloat()/total else 0f
            AppProgressBar(progress=progress,modifier=Modifier.fillMaxWidth().padding(top=8.dp),color=if(kind=="收入") incomeTint else expenseTint)
            Text("${"%.1f".format(progress*100)}%",style=MaterialTheme.typography.labelSmall)
        } }
        }}
        item {Text(tr("statistics_note"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
    }
}
@Composable fun AssetsScreen(state:LedgerState,onEdit:(Asset)->Unit,onAdd:()->Unit,onRefresh:()->Unit,onLoan:(String)->Unit) {
    val tr=LocalStrings.current
    val context=androidx.compose.ui.platform.LocalContext.current
    val preferences=remember(context) {context.getSharedPreferences("asset-list",android.content.Context.MODE_PRIVATE)}
    var sort by rememberSaveable {mutableStateOf(runCatching {AssetSort.valueOf(preferences.getString("sort",null)?:"")}.getOrDefault(AssetSort.UPDATED))}
    var sortOpen by remember {mutableStateOf(false)}
    val sum=NativeCore.total(state.assets.map {it.baseAmount})
    LazyColumn(modifier=Modifier.testTag("assetsList"),state=rememberPageListState(),contentPadding=pagePadding(),verticalArrangement=Arrangement.spacedBy(if(LocalAppStyle.current==AppStyle.MATERIAL) 3.dp else 0.dp)) {
        item {HeroCard {
            Text(tr("assets_total_title"),color=heroTextColor())
            Text(money(sum,state.settings.base),style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold,color=heroTextColor())
        } }
        item {Row(Modifier.padding(top=20.dp,bottom=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(tr("holdings_title"),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            Box {
                AppIconButton(onClick={sortOpen=true},modifier=Modifier.testTag("assetSort").semantics {contentDescription="${tr("asset_sort")} · ${tr(sort.labelKey)}"}) {Icon(Icons.Outlined.Sort,null)}
                AppOptionsMenu(sortOpen,{sortOpen=false},AssetSort.entries.map {it.name to tr(it.labelKey)},sort.name,{
                    sort=AssetSort.valueOf(it);preferences.edit().putString("sort",it).apply();sortOpen=false
                })
            }
            AppIconButton(onClick=onRefresh,enabled=state.assets.isNotEmpty()&&!state.refreshingAssets,
                modifier=Modifier.testTag("refreshAssets").semantics {contentDescription=tr(if(state.refreshingAssets) "refreshing_assets" else "refresh_assets")}) {
                if(state.refreshingAssets) AppLoadingIndicator(Modifier.size(24.dp)) else Icon(Icons.Outlined.Refresh,null)
            }
            AppButton(tr("add_asset"),onAdd)
        }}
        if(state.refreshingAssets) item {Text(tr("refreshing_assets"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        state.assetRefreshResult?.let {result -> item {
            Column(Modifier.semantics {liveRegion=androidx.compose.ui.semantics.LiveRegionMode.Polite},verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(listOfNotNull(tr("assets_refresh_updated",result.updated),
                    if(result.skipped>0) tr("assets_refresh_skipped",result.skipped) else null,
                    if(result.failures.isNotEmpty()) tr("assets_refresh_failed",result.failures.size) else null).joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                if(result.skipped>0) Text(tr("assets_refresh_manual"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                result.failures.forEach {failure -> Text(listOf(failure.name,tr.error(failure.reason)).filter {it.isNotBlank()}.joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)}
            }
        }}
        if(state.assets.isEmpty()) item {EmptyCard(tr("empty_assets_title"),tr("empty_assets_body"),tr("add_first_asset"),onAdd)}
        AssetKind.entries.forEach {kind ->
            val assets=sort.sorted(state.assets.filter {it.kind==kind})
            item {Row(Modifier.fillMaxWidth().padding(top=20.dp,bottom=8.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                Text(tr(kind.labelKey),style=MaterialTheme.typography.titleMedium)
                Box(Modifier.weight(1f).padding(start=16.dp)) {AssetAmount(NativeCore.total(assets.map {it.baseAmount}),state.settings.base)}
            }}
            if(assets.isEmpty()) item {Text(tr("empty_asset_group"),Modifier.padding(12.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
            itemsIndexed(assets,key={_,it->it.id}) {index,a ->
                HoldingRow(a,state.settings.base,!state.refreshingAssets,index,assets.size) {onEdit(a)}
            }
        }
        item {Row(Modifier.fillMaxWidth().padding(top=20.dp,bottom=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(tr("loans"),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            AppSecondaryButton({onLoan("new")},modifier=Modifier.testTag("addLoan")) {Text(tr("add_loan"))}
        }}
        if(state.loans.isEmpty()) item {Text(tr("empty_loans"),Modifier.padding(12.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
        itemsIndexed(state.loans,key={_,it->"loan-${it.id}"}) {index,loan ->
            val remaining=loanOutstanding(state.loanEvents.filter {it.loanId==loan.id})
            ListPanel(index,state.loans.size,{onLoan(loan.id)}) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(loan.name,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                    Text(money(remaining,loan.currency),fontWeight=FontWeight.SemiBold)
                }
                Text(tr(if(remaining==0L) "loan_settled" else if(loan.borrowed) "loan_borrowed" else "loan_lent"),color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
@Composable fun Picker(label:String,options:List<String>,selected:String,onSelect:(String)->Unit,enabled:Boolean=true,
    tag:String="",extraLabel:String?=null,onExtra:(()->Unit)?=null,quiet:Boolean=false,ellipsize:Boolean=false,modifier:Modifier=Modifier) {
    val tr=LocalStrings.current
    if(LocalAppStyle.current==AppStyle.MIUIX && extraLabel==null && label.isNotBlank() && !ellipsize) {
        top.yukonga.miuix.kmp.basic.Card(Modifier.fillMaxWidth()) {
            SettingDropdown(label,options.map {it to it},selected,onSelect,enabled,tag)
        }
        return
    }
    var open by remember {mutableStateOf(false)}
    Box(modifier,propagateMinConstraints=true) {
        val triggerModifier=Modifier.fillMaxWidth().heightIn(min=52.dp).testTag(tag)
            .semantics {contentDescription=label.ifBlank {tr("currency")}}
        val triggerContent:@Composable RowScope.()->Unit={
            Text(if(label.isBlank()) tr.label(selected) else "$label  ·  ${tr.label(selected)}",Modifier.weight(1f),maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis);Icon(Icons.Outlined.ExpandMore,null)
        }
        if(quiet && LocalAppStyle.current==AppStyle.GLASS) {
            Row(triggerModifier.glassContentSurface(RoundedCornerShape(16.dp))
                .clickable(enabled=enabled,role=androidx.compose.ui.semantics.Role.Button,onClick={open=true})
                .padding(horizontal=18.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface.copy(alpha=if(enabled) 1f else .4f)) {triggerContent()}
            }
        } else AppSecondaryButton(onClick={open=true},enabled=enabled,modifier=triggerModifier,content=triggerContent)
        AppOptionsMenu(open,{open=false},options.map {it to tr.label(it)},selected,{open=false;onSelect(it)},extraLabel,onExtra={open=false;onExtra?.invoke()})
    }
}

/** Currency codes are sufficient visually; the picker keeps a spoken currency label. */
@Composable fun CurrencyPicker(selected:String,onSelect:(String)->Unit,enabled:Boolean=true,tag:String="",modifier:Modifier=Modifier) {
    Picker("",currencies,selected,onSelect,enabled=enabled,tag=tag,modifier=modifier)
}
