package com.qianzong.app.ui

import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.qianzong.app.data.AppStyle
import top.yukonga.miuix.kmp.squircle.squircleSurface

fun groupShape(index:Int,count:Int)=RoundedCornerShape(
    topStart=if(index==0) 24.dp else 0.dp,topEnd=if(index==0) 24.dp else 0.dp,
    bottomStart=if(index==count-1) 24.dp else 0.dp,bottomEnd=if(index==count-1) 24.dp else 0.dp)

/** Continuous filled group while each row stays a separate lazy-list item. */
@Composable fun Modifier.joinedSurface(index:Int,count:Int,selected:Boolean=false):Modifier {
    val shape=groupShape(index,count)
    val colors=MaterialTheme.colorScheme
    val glass=LocalAppStyle.current==AppStyle.GLASS
    val surface=when(LocalAppStyle.current) {
        AppStyle.GLASS -> Modifier.glassContentSurface(shape)
        AppStyle.MIUIX -> {
            val radius=top.yukonga.miuix.kmp.basic.CardDefaults.CornerRadius
            val top=if(index==0) radius else 0.dp
            val bottom=if(index==count-1) radius else 0.dp
            Modifier.squircleSurface(colors.surface,top,top,bottom,bottom)
        }
        AppStyle.MATERIAL -> Modifier.clip(shape).background(colors.surface)
    }
    val outline=if(glass) colors.onSurface.copy(alpha=.28f) else colors.outlineVariant.copy(alpha=.65f)
    return then(surface).then(if(selected) Modifier.background(colors.secondaryContainer) else Modifier).drawWithContent {
        drawContent()
        val stroke=1.dp.toPx()
        if(index<count-1) drawLine(outline.copy(alpha=.35f),Offset(16.dp.toPx(),size.height-stroke/2),Offset(size.width-16.dp.toPx(),size.height-stroke/2),stroke)
    }
}

@Composable fun ListPanel(index:Int,count:Int,onClick:(()->Unit)?=null,content:@Composable ColumnScope.()->Unit) {
    if(LocalAppStyle.current==AppStyle.MATERIAL) {
        val shape=groupShape(index,count)
        Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface)
            .then(if(onClick!=null) Modifier.clickable(onClick=onClick) else Modifier).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
    } else Column(Modifier.fillMaxWidth().joinedSurface(index,count)
        .then(if(onClick!=null) Modifier.clickable(onClick=onClick) else Modifier).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
}
class SettingsRows {
    val rows=mutableListOf<Pair<Boolean,@Composable ()->Unit>>()
    fun row(content:@Composable ()->Unit) {rows+=false to content}
    fun nativeRow(content:@Composable ()->Unit) {rows+=true to content}
}
/** Keep the heading, rows and trailing gap in the same reveal so following content moves smoothly. */
@Composable fun SettingsReveal(visible:Boolean,content:@Composable ColumnScope.()->Unit) {
    AnimatedVisibility(visible,
        modifier=Modifier.fillMaxWidth().testTag("settingsReveal"),
        enter=expandVertically(tween(360,easing=FastOutSlowInEasing),expandFrom=Alignment.Top)+fadeIn(tween(240,delayMillis=60)),
        exit=shrinkVertically(tween(240,easing=FastOutSlowInEasing),shrinkTowards=Alignment.Top)+fadeOut(tween(160))) {
        Column(Modifier.fillMaxWidth().padding(bottom=16.dp),verticalArrangement=Arrangement.spacedBy(16.dp),content=content)
    }
}
@Composable fun SettingsSection(title:String,content:SettingsRows.()->Unit) {
    val rows=SettingsRows().apply(content).rows
    if(LocalAppStyle.current==AppStyle.MIUIX) {
        Column {
            top.yukonga.miuix.kmp.basic.SmallTitle(title)
            top.yukonga.miuix.kmp.basic.Card(Modifier.fillMaxWidth()) {
                rows.forEach {(native,row)->
                    if(native) row() else Box(Modifier.fillMaxWidth().padding(16.dp)) {row()}
                }
            }
        }
        return
    }
    Text(title,Modifier.padding(start=8.dp,top=8.dp),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
    if(LocalAppStyle.current==AppStyle.MATERIAL) Column(verticalArrangement=Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed {i,entry->ListPanel(i,rows.size) {entry.second()}}
    } else AppCard {rows.forEach {it.second()}}
}
@Composable fun FullWidthChoices(options:List<Pair<String,String>>,selected:String,onSelect:(String)->Unit) {
    val style=LocalAppStyle.current
    val textStyle=when(style) {
        AppStyle.MIUIX->top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button
        AppStyle.MATERIAL->MaterialTheme.typography.labelLarge
        AppStyle.GLASS->MaterialTheme.typography.bodyLarge
    }.copy(fontWeight=FontWeight.SemiBold)
    val measurer=rememberTextMeasurer()
    val density=LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Keep readable type at large font scales: stack choices before labels wrap in narrow halves.
        val padding=when(style) {AppStyle.MATERIAL->48.dp;AppStyle.MIUIX->32.dp;AppStyle.GLASS->36.dp}
        val available=with(density) {((maxWidth-8.dp*(options.size-1))/options.size.coerceAtLeast(1)-padding).toPx()}
        val stacked=options.any {measurer.measure(it.second,textStyle,softWrap=false).size.width>available}
        val button:@Composable (Pair<String,String>,Modifier)->Unit={ (value,label),base ->
            val modifier=base.semantics {this.selected=value==selected}
            if(value==selected) AppButton(label,{onSelect(value)},modifier)
            else AppSecondaryButton({onSelect(value)},modifier) {Text(label,textAlign=TextAlign.Center)}
        }
        if(stacked) Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            options.forEach {button(it,Modifier.fillMaxWidth())}
        } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            options.forEach {button(it,Modifier.weight(1f).fillMaxHeight())}
        }
    }
}
@Composable fun IncomeExpenseChoice(income:Boolean,onSelect:(Boolean)->Unit) {
    val tr=LocalStrings.current
    if(LocalAppStyle.current==AppStyle.MIUIX) {
        top.yukonga.miuix.kmp.basic.TabRow(tabs=listOf(tr.label("支出"),tr.label("收入")),selectedTabIndex=if(income) 1 else 0,
            onTabSelected={onSelect(it==1)},modifier=Modifier.fillMaxWidth())
        return
    }
    FullWidthChoices(listOf("expense" to tr.label("支出"),"income" to tr.label("收入")),if(income) "income" else "expense") {onSelect(it=="income")}
}
