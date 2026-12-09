package com.qianzong.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable internal fun CompactFormRow(first:@Composable (Modifier)->Unit,second:@Composable (Modifier)->Unit,firstWeight:Float=1f) {
    val fontScale=LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if(maxWidth>=320.dp && fontScale<=1.2f) Row(Modifier.fillMaxWidth().testTag("tradeCompactRow"),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            first(Modifier.weight(firstWeight));second(Modifier.weight(1f))
        } else Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {first(Modifier.fillMaxWidth());second(Modifier.fillMaxWidth())}
    }
}

/** Optional guidance stays available without expanding every form by default. */
@Composable internal fun FormHelp(text:String) {
    var expanded by rememberSaveable(text) {mutableStateOf(false)}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        AppTextButton({expanded=!expanded},Modifier.testTag("formHelp")) {Text(LocalStrings.current(if(expanded) "form_help_hide" else "form_help"))}
        if(expanded) Text(text,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
