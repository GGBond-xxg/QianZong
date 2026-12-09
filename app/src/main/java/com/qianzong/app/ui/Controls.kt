@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.qianzong.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import com.qianzong.app.data.AppStyle
import java.time.*

@Composable fun DialogSystemBars() {
    val view=LocalView.current
    val light=MaterialTheme.colorScheme.background.luminance()>.5f
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.let {window->
            androidx.core.view.WindowCompat.getInsetsController(window,view).apply {
                isAppearanceLightStatusBars=light
                isAppearanceLightNavigationBars=light
            }
        }
    }
}

@Composable fun AppIconButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,content:@Composable ()->Unit) {
    when(LocalAppStyle.current) {
        AppStyle.MATERIAL -> IconButton(onClick,modifier,enabled,content=content)
        AppStyle.MIUIX -> top.yukonga.miuix.kmp.basic.IconButton(onClick=onClick,
            modifier=modifier.sizeIn(minWidth=48.dp,minHeight=48.dp).alpha(if(enabled) 1f else .38f)
                .semantics(mergeDescendants=true) {role=Role.Button;if(!enabled) disabled()},
            enabled=enabled,content=content)
        AppStyle.GLASS -> GlassAction(onClick,modifier.size(48.dp),enabled,contentPadding=PaddingValues(0.dp),shape=CircleShape) {content()}
    }
}

@Composable fun ChoiceChip(value:String,selected:Boolean,onClick:()->Unit) {
    val text=LocalStrings.current.label(value)
    when(LocalAppStyle.current) {
        AppStyle.MATERIAL -> FilterChip(selected,onClick,shape=RoundedCornerShape(16.dp),label={Text(text)},modifier=Modifier.heightIn(min=48.dp))
        AppStyle.MIUIX -> top.yukonga.miuix.kmp.basic.Button(onClick=onClick,modifier=Modifier.heightIn(min=48.dp),
            colors=if(selected) top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColorsPrimary() else top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors()) {
            top.yukonga.miuix.kmp.basic.Text(text)
        }
        AppStyle.GLASS -> GlassAction(onClick,Modifier.semantics {this.selected=selected},primary=selected) {
            Text(text,fontWeight=if(selected) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}

@Composable fun AppRadioButton(selected:Boolean,onClick:(()->Unit)?,enabled:Boolean=true) {
    when(LocalAppStyle.current) {
        AppStyle.MATERIAL -> RadioButton(selected,onClick,enabled=enabled)
        AppStyle.MIUIX -> Box(Modifier.size(48.dp),contentAlignment=Alignment.Center) {top.yukonga.miuix.kmp.basic.RadioButton(selected,onClick,enabled=enabled)}
        AppStyle.GLASS -> Box(Modifier.size(48.dp).then(if(onClick!=null) Modifier.selectable(selected,enabled=enabled,role=Role.RadioButton,onClick=onClick) else Modifier),contentAlignment=Alignment.Center) {
            Box(Modifier.size(26.dp).glassSurface(CircleShape).background(if(selected) MaterialTheme.colorScheme.primary else Color.Transparent,CircleShape),contentAlignment=Alignment.Center) {
                if(selected) Icon(Icons.Outlined.Check,null,Modifier.size(18.dp),MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}
@Composable fun AppSwitch(checked:Boolean,onCheckedChange:(Boolean)->Unit,enabled:Boolean=true,modifier:Modifier=Modifier) {
    when(LocalAppStyle.current) {
        AppStyle.MATERIAL -> Switch(checked,onCheckedChange,modifier=modifier,enabled=enabled)
        AppStyle.MIUIX -> top.yukonga.miuix.kmp.basic.Switch(checked,onCheckedChange,modifier=modifier,enabled=enabled)
        AppStyle.GLASS -> com.qianzong.app.ui.glass.LiquidToggle(checked,onCheckedChange,modifier,enabled)
    }
}
@Composable fun AppSlider(value:Float,onValueChange:(Float)->Unit,valueRange:ClosedFloatingPointRange<Float>,steps:Int,onValueChangeFinished:()->Unit,enabled:Boolean,modifier:Modifier=Modifier) {
    when(LocalAppStyle.current) {
        AppStyle.MIUIX -> top.yukonga.miuix.kmp.basic.Slider(value,onValueChange,modifier=modifier,valueRange=valueRange,steps=steps,onValueChangeFinished=onValueChangeFinished,enabled=enabled)
        AppStyle.MATERIAL -> Slider(value,onValueChange,modifier=modifier,valueRange=valueRange,steps=steps,onValueChangeFinished=onValueChangeFinished,enabled=enabled)
        AppStyle.GLASS -> com.qianzong.app.ui.glass.LiquidSlider(value,onValueChange,valueRange,steps,onValueChangeFinished,enabled,modifier)
    }
}

/** Each popup owns its background source, so cross-window coordinates cannot go stale. */
@Composable fun AppModal(show:Boolean,title:String,onDismiss:()->Unit,solidSurface:Boolean=false,content:@Composable ColumnScope.()->Unit) {
    when(LocalAppStyle.current) {
        AppStyle.MIUIX -> {
            var dismissing by remember {mutableStateOf(false)}
            top.yukonga.miuix.kmp.window.WindowDialog(show=show && !dismissing,title=title,
                onDismissRequest={dismissing=true},
                onDismissFinished={if(dismissing) {dismissing=false;onDismiss()}}) {
                DialogSystemBars()
                // Miuix and Material expose different LocalContentColor instances.
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    Column(verticalArrangement=Arrangement.spacedBy(16.dp),content=content)
                }
            }
        }
        AppStyle.MATERIAL -> if(show) BasicAlertDialog(onDismissRequest=onDismiss) {
            DialogSystemBars()
            Surface(shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {Text(title,style=MaterialTheme.typography.headlineSmall);content()}
            }
        }
        AppStyle.GLASS -> if(show) Dialog(onDismissRequest=onDismiss) {
            DialogSystemBars()
            if(solidSurface) Surface(shape=RoundedCornerShape(32.dp),color=MaterialTheme.colorScheme.surface) {
                CompositionLocalProvider(LocalGlassBackdrop provides null) {
                Column(Modifier.fillMaxWidth().padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                    Text(title,style=MaterialTheme.typography.headlineSmall);content()
                }
                }
            } else ThemeCanvas(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))) {
                Column(Modifier.fillMaxWidth().glassSurface(RoundedCornerShape(32.dp),emphasis=true).padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                    Text(title,style=MaterialTheme.typography.headlineSmall);content()
                }
            }
        }
    }
}

@Composable fun DateTimeControls(time:Long,onTimeChange:(Long)->Unit,compact:Boolean=false) {
    val tr=LocalStrings.current
    val dt=Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
    var dateOpen by rememberSaveable {mutableStateOf(false)}
    var timeOpen by rememberSaveable {mutableStateOf(false)}
    var hour by remember(timeOpen) {mutableStateOf(dt.hour.toString().padStart(2,'0'))}
    var minute by remember(timeOpen) {mutableStateOf(dt.minute.toString().padStart(2,'0'))}
    if(compact) CompactFormRow({modifier->AppSecondaryButton({dateOpen=true},modifier) {Icon(Icons.Outlined.CalendarMonth,tr("choose_date"));Spacer(Modifier.width(6.dp));Text(dt.toLocalDate().toString(),Modifier.testTag("tradeDateValue"),maxLines=1,softWrap=false)}},
        {modifier->AppSecondaryButton({timeOpen=true},modifier) {Icon(Icons.Outlined.Schedule,tr("choose_time"));Spacer(Modifier.width(6.dp));Text("%02d:%02d".format(dt.hour,dt.minute),maxLines=1,softWrap=false)}},firstWeight=1.5f)
    else {
        AppSecondaryButton({dateOpen=true},Modifier.fillMaxWidth()) {Icon(Icons.Outlined.CalendarMonth,null);Spacer(Modifier.width(8.dp));Text(tr("date_value" ,dt.toLocalDate()))}
        AppSecondaryButton({timeOpen=true},Modifier.fillMaxWidth()) {Icon(Icons.Outlined.Schedule,null);Spacer(Modifier.width(8.dp));Text(tr("time_value").format(dt.hour,dt.minute))}
    }
    AppDatePicker(dateOpen,dt.toLocalDate(),{dateOpen=false}) {day->
        onTimeChange(day.atTime(dt.toLocalTime()).atZone(dt.zone).toInstant().toEpochMilli());dateOpen=false
    }
    AppModal(timeOpen,tr("choose_time"),{timeOpen=false}) {
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            AppField(hour,{hour=it.filter(Char::isDigit).take(2)},tr("hour_label"),Modifier.weight(1f),KeyboardOptions(keyboardType=KeyboardType.Number))
            AppField(minute,{minute=it.filter(Char::isDigit).take(2)},tr("minute_label"),Modifier.weight(1f),KeyboardOptions(keyboardType=KeyboardType.Number))
        }
        AppButton(tr("done"),{onTimeChange(dt.withHour(hour.toInt()).withMinute(minute.toInt()).withSecond(0).toInstant().toEpochMilli());timeOpen=false},Modifier.fillMaxWidth(),hour.toIntOrNull() in 0..23 && minute.toIntOrNull() in 0..59)
    }
}
