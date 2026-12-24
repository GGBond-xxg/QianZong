package com.qianzong.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.qianzong.app.data.AppStyle
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable internal fun CompactFormRow(first:@Composable (Modifier)->Unit,second:@Composable (Modifier)->Unit,firstWeight:Float=1f,matchSecondHeight:Boolean=false) {
    val fontScale=LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if(maxWidth>=320.dp && fontScale<=1.2f && matchSecondHeight) {
            // Measure the field once, then give its companion the same height in this layout pass.
            // Material floating labels occupy space above the outlined surface.
            val labelInset=if(LocalAppStyle.current==AppStyle.MATERIAL) with(LocalDensity.current) {MaterialTheme.typography.bodySmall.lineHeight.toDp()/2} else 0.dp
            Layout(modifier=Modifier.fillMaxWidth().testTag("tradeCompactRow"),content={
                Box(propagateMinConstraints=true) {first(Modifier.fillMaxWidth())}
                Box(Modifier.padding(top=labelInset),propagateMinConstraints=true) {second(Modifier.fillMaxWidth())}
            }) {children,constraints->
                val gap=10.dp.roundToPx()
                val available=(constraints.maxWidth-gap).coerceAtLeast(0)
                val firstWidth=(available*firstWeight/(firstWeight+1f)).roundToInt()
                val field=children[0].measure(Constraints.fixedWidth(firstWidth).copy(maxHeight=constraints.maxHeight))
                val companion=children[1].measure(Constraints.fixed(available-firstWidth,field.height))
                layout(constraints.maxWidth,field.height) {
                    field.placeRelative(0,0)
                    companion.placeRelative(firstWidth+gap,0)
                }
            }
        } else if(maxWidth>=320.dp && fontScale<=1.2f) Row(Modifier.fillMaxWidth().testTag("tradeCompactRow"),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=androidx.compose.ui.Alignment.Bottom) {
            Box(Modifier.weight(firstWeight)) {first(Modifier.fillMaxWidth())}
            Box(Modifier.weight(1f)) {second(Modifier.fillMaxWidth())}
        } else Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {first(Modifier.fillMaxWidth());second(Modifier.fillMaxWidth())}
    }
}

@Composable internal fun FormValueSummary(text:String) {
    Surface(Modifier.fillMaxWidth().testTag("formValueSummary"),shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.45f)) {
        Text(text,Modifier.padding(horizontal=12.dp,vertical=8.dp),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable internal fun FormActions(hasDelete:Boolean,save:@Composable (Modifier)->Unit,delete:@Composable (Modifier)->Unit) {
    if(hasDelete) CompactFormRow({save(it.heightIn(min=56.dp))},{delete(it.heightIn(min=56.dp))},firstWeight=1.4f)
    else save(Modifier.fillMaxWidth().heightIn(min=56.dp))
}

/** Keep full stored precision until the user actually changes the quantity. */
@Composable internal fun QuantityField(value:String,onValueChange:(String)->Unit,label:String,modifier:Modifier=Modifier) {
    var source by remember {mutableStateOf(value)}
    var text by remember {mutableStateOf(quantityDisplay(value))}
    val display=if(source==value) text else quantityDisplay(value)
    SideEffect {if(source!=value) {source=value;text=display}}
    AppField(display,{edited->
        if(edited.substringAfter('.',"").length<=4) {
            source=edited;text=edited;onValueChange(edited)
        }
    },label,modifier,KeyboardOptions(keyboardType=KeyboardType.Decimal))
}
private fun quantityDisplay(value:String):String = value.takeIf {it.isNotBlank()}?.let {
    runCatching {BigDecimal(it).setScale(4,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()}.getOrDefault(it)
}?:""
