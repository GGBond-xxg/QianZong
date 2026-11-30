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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.qianzong.app.data.AppStyle

fun groupShape(index:Int,count:Int)=RoundedCornerShape(
    topStart=if(index==0) 24.dp else 0.dp,topEnd=if(index==0) 24.dp else 0.dp,
    bottomStart=if(index==count-1) 24.dp else 0.dp,bottomEnd=if(index==count-1) 24.dp else 0.dp)

@Composable fun ListPanel(index:Int,count:Int,onClick:(()->Unit)?=null,content:@Composable ColumnScope.()->Unit) {
    if(LocalAppStyle.current==AppStyle.MATERIAL) {
        val shape=groupShape(index,count)
        Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface)
            .then(if(onClick!=null) Modifier.clickable(onClick=onClick) else Modifier).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
    } else AppCard(onClick=onClick,content=content)
}
class SettingsRows {
    val rows=mutableListOf<@Composable ()->Unit>()
    fun row(content:@Composable ()->Unit) {rows+=content}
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
    Text(title,Modifier.padding(start=8.dp,top=8.dp),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
    if(LocalAppStyle.current==AppStyle.MATERIAL) Column(verticalArrangement=Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed {i,row->ListPanel(i,rows.size) {row()}}
    } else AppCard {rows.forEach {it()}}
}
@Composable fun FullWidthChoices(options:List<Pair<String,String>>,selected:String,onSelect:(String)->Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        options.forEach { (value,label) ->
            val modifier=Modifier.weight(1f).semantics {this.selected=value==selected}
            if(value==selected) AppButton(label,{onSelect(value)},modifier)
            else AppSecondaryButton({onSelect(value)},modifier) {Text(label)}
        }
    }
}
@Composable fun IncomeExpenseChoice(income:Boolean,onSelect:(Boolean)->Unit) {
    val tr=LocalStrings.current
    FullWidthChoices(listOf("expense" to tr.label("支出"),"income" to tr.label("收入")),if(income) "income" else "expense") {onSelect(it=="income")}
}
