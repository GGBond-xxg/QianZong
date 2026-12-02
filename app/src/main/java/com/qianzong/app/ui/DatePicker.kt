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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qianzong.app.data.AppStyle
import com.qianzong.app.data.Period
import com.qianzong.app.data.periodRange
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

internal fun periodMark(period:Period,tr:Strings):String =
    if(tr.locale.language=="zh") tr.label(period.label) else when(period) {
        Period.DAY->"D";Period.WEEK->"W";Period.MONTH->"M";Period.YEAR->"Y"
    }

internal fun calendarRangeLabel(date:LocalDate,period:Period):String = when(period) {
    Period.DAY->date.toString()
    Period.WEEK->periodRange(date,period).let {"${it.start} — ${it.end.minusDays(1)}"}
    Period.MONTH->YearMonth.from(date).toString()
    Period.YEAR->date.year.toString()
}

/** ISO input is strict: invalid dates must never silently roll into another month. */
internal fun parseCalendarDate(text:String):LocalDate? =
    if(Regex("\\d{4}-\\d{2}-\\d{2}").matches(text)) runCatching {LocalDate.parse(text)}.getOrNull()?.takeIf {it.year in 1..9999} else null

@Composable fun AppDatePicker(show:Boolean,initialDate:LocalDate,onDismiss:()->Unit,
    resetLabel:String?=null,onReset:(()->Unit)?=null,initialPeriod:Period?=null,entryDates:Set<LocalDate> = emptySet(),
    onPeriodConfirm:((LocalDate,Period)->Unit)?=null,onConfirm:(LocalDate)->Unit) {
    val tr=LocalStrings.current
    var selected by rememberSaveable {mutableStateOf(initialDate.toString())}
    var monthText by rememberSaveable {mutableStateOf(YearMonth.from(initialDate).toString())}
    var input by rememberSaveable {mutableStateOf(false)}
    var typed by rememberSaveable {mutableStateOf(selected)}
    var periodName by rememberSaveable {mutableStateOf((initialPeriod?:Period.DAY).name)}
    var wasOpen by rememberSaveable {mutableStateOf(false)}
    // Keep the dialog mounted while it exits; reset the draft only when opening.
    LaunchedEffect(show) {
        if(show && !wasOpen) {
            selected=initialDate.toString();monthText=YearMonth.from(initialDate).toString()
            typed=selected;input=false;periodName=(initialPeriod?:Period.DAY).name
        }
        wasOpen=show
    }
    val entryMonths=remember(entryDates) {entryDates.map(YearMonth::from).toSet()}
    val entryYears=remember(entryDates) {entryDates.map {it.year}.toSet()}
    val period=Period.valueOf(periodName)
    val day=LocalDate.parse(selected)
    val month=YearMonth.parse(monthText)
    val parsed=if(input) parseCalendarDate(typed) else day
    val calendarHeight=(LocalConfiguration.current.screenHeightDp.dp-240.dp).coerceIn(160.dp,600.dp)
    AppModal(show,tr("choose_date"),onDismiss) {
        Column(Modifier.heightIn(max=calendarHeight).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(initialPeriod!=null) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Period.entries.forEach {option->
                        CalendarOption(periodMark(option,tr),{
                            if(input) parseCalendarDate(typed)?.let {selected=it.toString();monthText=YearMonth.from(it).toString()}
                            input=false;periodName=option.name
                        },Modifier.weight(1f).testTag("calendarPeriod-${option.name}").semantics {
                            this.selected=period==option;contentDescription=tr.label(option.label)
                        },primary=period==option)
                    }
                }
                Text(parsed?.let {calendarRangeLabel(it,period)}?:tr("date_invalid"),
                    Modifier.testTag("calendarRange"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
            }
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
            } else if(initialPeriod!=null && period in listOf(Period.MONTH,Period.YEAR)) {
                val firstYear=((month.year-1)/12)*12+1
                val yearMode=period==Period.YEAR
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    AppIconButton({monthText=(if(yearMode) YearMonth.of(firstYear-12,1) else month.minusYears(1)).toString()},
                        Modifier.testTag("calendarPrevious"),enabled=if(yearMode) firstYear>1 else month.year>1) {
                        Icon(Icons.Outlined.ChevronLeft,tr("calendar_previous_period"))
                    }
                    AppTextButton({typed=selected;input=true},Modifier.weight(1f).testTag("dateInputToggle")) {
                        Text(if(yearMode) "$firstYear — ${minOf(firstYear+11,9999)}" else month.year.toString(),fontWeight=FontWeight.SemiBold)
                        Icon(Icons.Outlined.Edit,tr("date_input_mode"),Modifier.size(16.dp))
                    }
                    AppIconButton({monthText=(if(yearMode) YearMonth.of(firstYear+12,1) else month.plusYears(1)).toString()},
                        Modifier.testTag("calendarNext"),enabled=if(yearMode) firstYear+12<=9999 else month.year<9999) {
                        Icon(Icons.Outlined.ChevronRight,tr("calendar_next_period"))
                    }
                }
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    repeat(4) {row->Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        repeat(3) {column->
                            val number=row*3+column
                            val year=if(yearMode) firstYear+number else month.year
                            if(year<=9999) {
                                val date=LocalDate.of(year,if(yearMode) 1 else number+1,1)
                                val chosen=day.year==year && (yearMode || day.month==date.month)
                                val hasEntries=if(yearMode) year in entryYears else YearMonth.from(date) in entryMonths
                                CalendarOption(if(yearMode) year.toString() else date.month.getDisplayName(TextStyle.SHORT,tr.locale),
                                    {selected=date.toString()},Modifier.weight(1f).testTag(if(yearMode) "calendarYear-$year" else "calendarMonth-${YearMonth.from(date)}")
                                        .semantics {this.selected=chosen;if(hasEntries) stateDescription=tr("calendar_has_entries")},primary=chosen,
                                    entryTag=if(hasEntries) "calendarEntry-${if(yearMode) year else YearMonth.from(date)}" else null)
                            } else Spacer(Modifier.weight(1f))
                        }
                    }}
                }
            } else {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                    AppIconButton({monthText=month.minusMonths(1).toString()},enabled=month>YearMonth.of(1,1)) {Icon(Icons.Outlined.ChevronLeft,tr("previous_month"))}
                    AppTextButton({typed=selected;input=true},Modifier.weight(1f).testTag("dateInputToggle").semantics {contentDescription=tr("date_input_mode")}) {Text(tr("calendar_month",month.year,month.monthValue),fontWeight=FontWeight.SemiBold);Icon(Icons.Outlined.Edit,null,Modifier.size(16.dp))}
                    AppIconButton({monthText=month.plusMonths(1).toString()},enabled=month<YearMonth.of(9999,12)) {Icon(Icons.Outlined.ChevronRight,tr("next_month"))}
                }
                Row {listOf("weekday_mon","weekday_tue","weekday_wed","weekday_thu","weekday_fri","weekday_sat","weekday_sun").forEach {Text(tr(it),Modifier.weight(1f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
                val skip=month.atDay(1).dayOfWeek.value-1
                Column {
                    repeat((skip+month.lengthOfMonth()+6)/7) {week->Row {
                        repeat(7) {column->
                            val number=week*7+column-skip+1
                            BoxWithConstraints(Modifier.weight(1f).height(48.dp),contentAlignment=Alignment.Center) {
                                val date=month.atDay(1).plusDays(number.toLong()-1)
                                if((number in 1..month.lengthOfMonth() || period==Period.WEEK) && date.year in 1..9999) {
                                    val diameter=minOf(40.dp,(maxWidth-4.dp).coerceAtLeast(1.dp))
                                    val range=periodRange(day,period)
                                    val chosen=date>=range.start && date<range.end
                                    val hasEntries=date in entryDates
                                    val circle=Modifier.size(diameter).testTag("calendarDay-$date").semantics {
                                        this.selected=chosen;contentDescription=date.toString()
                                        if(hasEntries) stateDescription=tr("calendar_has_entries")
                                    }
                                    val dayContent:@Composable ()->Unit={
                                        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                                            Text(date.dayOfMonth.toString(),Modifier.offset(y=if(hasEntries) (-2).dp else 0.dp),style=MaterialTheme.typography.labelMedium,
                                                color=if(chosen) MaterialTheme.colorScheme.onPrimary else if(date.month!=month.month) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                                            if(hasEntries) EntryDot(chosen,Modifier.align(Alignment.BottomCenter).padding(bottom=4.dp).testTag("calendarEntry-$date"))
                                        }
                                    }
                                    if(LocalAppStyle.current==AppStyle.GLASS) {
                                        GlassAction({selected=date.toString()},circle,primary=chosen,contentPadding=PaddingValues(0.dp)) {dayContent()}
                                    } else Box(circle.clip(CircleShape).background(if(chosen) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent)
                                        .selectable(chosen,role=Role.RadioButton,onClick={selected=date.toString()}),contentAlignment=Alignment.Center) {
                                        dayContent()
                                    }
                                }
                            }
                        }
                    }}
                }
            }
            if(initialPeriod!=null) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                EntryDot(false)
                Text(tr("calendar_has_entries"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                if(resetLabel!=null && onReset!=null) AppTextButton(onReset,Modifier.testTag("resetCalendar")) {Text(resetLabel)}
                else AppTextButton({val today=LocalDate.now();selected=today.toString();typed=selected;monthText=YearMonth.from(today).toString()}) {Text(tr("today"))}
                Spacer(Modifier.weight(1f))
                AppButton(tr("done"),{parsed?.let {if(onPeriodConfirm!=null) onPeriodConfirm(it,period) else onConfirm(it)}},Modifier.testTag("confirmDate"),enabled=parsed!=null)
            }
    }
}

@Composable private fun CalendarOption(text:String,onClick:()->Unit,modifier:Modifier,primary:Boolean,entryTag:String?=null) {
    Box(modifier.semantics {
        this.text=AnnotatedString(text);role=Role.RadioButton;onClick {onClick();true}
    }) {
        if(primary) AppButton(text,onClick,Modifier.fillMaxWidth().clearAndSetSemantics {})
        else AppSecondaryButton(onClick,Modifier.fillMaxWidth().clearAndSetSemantics {}) {Text(text,maxLines=1)}
        if(entryTag!=null) EntryDot(primary,Modifier.align(Alignment.BottomCenter).padding(bottom=4.dp).testTag(entryTag))
    }
}

@Composable private fun EntryDot(selected:Boolean,modifier:Modifier=Modifier) {
    Box(modifier.size(4.dp).background(if(selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,CircleShape))
}
