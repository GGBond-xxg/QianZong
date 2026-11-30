package com.qianzong.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.qianzong.app.data.AppStyle

@Composable fun AppLoadingIndicator(modifier:Modifier=Modifier) {
    when(LocalAppStyle.current) {
        AppStyle.MATERIAL -> CircularProgressIndicator(modifier)
        AppStyle.MIUIX -> top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator(modifier,color=MaterialTheme.colorScheme.primary)
        AppStyle.GLASS -> {
            val motion=LocalMotionEnabled.current
            val rotation=if(motion) {
                val transition=rememberInfiniteTransition(label="glassSpinner")
                val angle by transition.animateFloat(0f,360f,infiniteRepeatable(tween(900,easing=LinearEasing)),label="glassSpinnerRotation")
                angle
            } else 0f
            val color=MaterialTheme.colorScheme.onSurface
            Canvas(modifier.size(24.dp).semantics {progressBarRangeInfo=ProgressBarRangeInfo.Indeterminate}) {
                rotate(rotation) {
                    repeat(12) {i->rotate(i*30f) {
                        drawLine(color.copy(alpha=(i+1)/12f),Offset(center.x,size.height*.12f),Offset(center.x,size.height*.28f),strokeWidth=size.width*.075f,cap=StrokeCap.Round)
                    }}
                }
            }
        }
    }
}
@Composable fun AppProgressBar(progress:Float,modifier:Modifier=Modifier,color:Color=MaterialTheme.colorScheme.primary) {
    when(LocalAppStyle.current) {
        AppStyle.MATERIAL -> LinearProgressIndicator(progress={progress},modifier=modifier,color=color)
        AppStyle.MIUIX -> top.yukonga.miuix.kmp.basic.LinearProgressIndicator(modifier,progress,
            colors=top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults.progressIndicatorColors(foregroundColor=color))
        AppStyle.GLASS -> Box(modifier.fillMaxWidth().height(6.dp).semantics {progressBarRangeInfo=ProgressBarRangeInfo(progress,0f..1f)}
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha=.14f),CircleShape)) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f,1f)).fillMaxHeight().background(color,CircleShape))
        }
    }
}
