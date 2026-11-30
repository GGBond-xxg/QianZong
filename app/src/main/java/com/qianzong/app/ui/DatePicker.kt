package com.qianzong.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qianzong.app.data.AppStyle
import java.time.LocalDate
import java.time.YearMonth

/** ISO input is strict: invalid dates must never silently roll into another month. */
internal fun parseCalendarDate(text:String):LocalDate? =
    if(Regex("\\d{4}-\\d{2}-\\d{2}").matches(text)) runCatching {LocalDate.parse(text)}.getOrNull()?.takeIf {it.year in 1..9999} else null

@Composable fun AppDatePicker(show:Boolean,initialDate:LocalDate,onDismiss:()->Unit,onConfirm:(LocalDate)->Unit) {
    if(!show) return
    val tr=LocalStrings.current
    var selected by rememberSaveable {mutableStateOf(initialDate.toString())}
    var monthText by rememberSaveable {mutableStateOf(YearMonth.from(initialDate).toString())}
    var input by rememberSaveable {mutableStateOf(false)}
    var typed by rememberSaveable {mutableStateOf(selected)}
    val day=LocalDate.parse(selected)
    val month=YearMonth.parse(monthText)
    val parsed=if(input) parseCalendarDate(typed) else day
    AppModal(true,tr("choose_date"),onDismiss) {
        Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            if(input) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(if(input) tr("date_input_mode") else selected,Modifier.weight(1f),style=MaterialTheme.typography.labelLarge)
                AppIconButton({
                    if(input) {parseCalendarDate(typed)?.let {selected=it.toString();monthText=YearMonth.from(it).toString()}}
                    else typed=selected
                    input=!input
                },Modifier.testTag("dateInputToggle")) {Icon(if(input) Icons.Outlined.CalendarMonth else Icons.Outlined.Edit,if(input) tr("date_calendar_mode") else tr("date_input_mode"))}
            }
            if(input) {
                AppField(typed,{typed=it.take(10)},tr("date_input_label"),Modifier.testTag("dateInput"),KeyboardOptions(keyboardType=KeyboardType.Ascii))
                if(parsed==null) Text(tr("date_invalid"),Modifier.semantics {error(tr("date_invalid"))},color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            } else {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                    AppIconButton({monthText=month.minusMonths(1).toString()},enabled=month>YearMonth.of(1,1)) {Icon(Icons.Outlined.ChevronLeft,tr("previous_month"))}
                    AppTextButton({typed=selected;input=true},Modifier.weight(1f).testTag("dateInputToggle").semantics {contentDescription=tr("date_input_mode")}) {Text(tr("calendar_month",month.year,month.monthValue),fontWeight=FontWeight.SemiBold);Icon(Icons.Outlined.Edit,null,Modifier.size(16.dp))}
                    AppIconButton({monthText=month.plusMonths(1).toString()},enabled=month<YearMonth.of(9999,12)) {Icon(Icons.Outlined.ChevronRight,tr("next_month"))}
                }
                Row {listOf("weekday_mon","weekday_tue","weekday_wed","weekday_thu","weekday_fri","weekday_sat","weekday_sun").forEach {Text(tr(it),Modifier.weight(1f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
                val skip=month.atDay(1).dayOfWeek.value-1
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    repeat((skip+month.lengthOfMonth()+6)/7) {week->Row {
                        repeat(7) {column->
                            val number=week*7+column-skip+1
                            BoxWithConstraints(Modifier.weight(1f).height(48.dp),contentAlignment=Alignment.Center) {
                                if(number in 1..month.lengthOfMonth()) {
                                    val date=month.atDay(number)
                                    val diameter=minOf(40.dp,(maxWidth-4.dp).coerceAtLeast(1.dp))
                                    val circle=Modifier.size(diameter).testTag("calendarDay-$date").semantics {this.selected=date==day;contentDescription=date.toString()}
                                    if(LocalAppStyle.current==AppStyle.GLASS) {
                                        GlassAction({selected=date.toString()},circle,primary=date==day,contentPadding=PaddingValues(0.dp)) {Text(number.toString(),style=MaterialTheme.typography.labelMedium)}
                                    } else Box(circle.clip(CircleShape).background(if(date==day) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent)
                                        .selectable(date==day,role=Role.RadioButton,onClick={selected=date.toString()}),contentAlignment=Alignment.Center) {
                                        Text(number.toString(),style=MaterialTheme.typography.labelMedium,color=if(date==day) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }}
                }
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                AppTextButton({val today=LocalDate.now();selected=today.toString();typed=selected;monthText=YearMonth.from(today).toString()}) {Text(tr("today"))}
                Spacer(Modifier.weight(1f))
                AppButton(tr("done"),{parsed?.let(onConfirm)},Modifier.testTag("confirmDate"),enabled=parsed!=null)
            }
    }
}
