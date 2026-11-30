package com.qianzong.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

val GroupCornerKey=SemanticsPropertyKey<Float>("GroupInnerCorner")

/** Same geometry as BondMail: 24dp outer corners, square joined edges, 3dp row gaps. */
@Composable fun GroupedLedgerRow(index:Int,count:Int,selected:Boolean,onClick:()->Unit,onLongClick:()->Unit,modifier:Modifier=Modifier,content:@Composable ()->Unit) {
    val interaction=remember {MutableInteractionSource()}
    val pressed by interaction.collectIsPressedAsState()
    val motion=LocalMotionEnabled.current
    val spec=tween<androidx.compose.ui.unit.Dp>(if(motion) 180 else 0,easing=CubicBezierEasing(.2f,0f,0f,1f))
    val top by animateDpAsState(if(selected||index==0) 24.dp else 0.dp,spec,label="groupTop")
    val bottom by animateDpAsState(if(selected||index==count-1) 24.dp else 0.dp,spec,label="groupBottom")
    val shape=RoundedCornerShape(top,top,bottom,bottom)
    val scale by animateFloatAsState(if(pressed) .985f else 1f,spring(dampingRatio=1f,stiffness=700f),label="groupPress")
    val color by animateColorAsState(if(selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,tween(if(motion) 180 else 0),label="groupSelected")
    Surface(modifier.fillMaxWidth().graphicsLayer {scaleX=scale;scaleY=scale}
        .testTag("groupRow$index").semantics {this.selected=selected;this[GroupCornerKey]=if(index==0) bottom.value else top.value},shape=shape,color=color) {
        Box(Modifier.clip(shape).combinedClickable(interactionSource=interaction,indication=androidx.compose.foundation.LocalIndication.current,role=Role.Button,onClick=onClick,onLongClick=onLongClick)
            .padding(horizontal=16.dp,vertical=12.dp)) {content()}
    }
}
