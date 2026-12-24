package com.qianzong.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable internal fun CompactFormRow(first:@Composable (Modifier)->Unit,second:@Composable (Modifier)->Unit,firstWeight:Float=1f) {
    val fontScale=LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if(maxWidth>=320.dp && fontScale<=1.2f) Row(Modifier.fillMaxWidth().testTag("tradeCompactRow"),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=androidx.compose.ui.Alignment.Bottom) {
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
