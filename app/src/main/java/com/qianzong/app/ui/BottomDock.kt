package com.qianzong.app.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.SemanticsPropertyKey
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.*
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import com.qianzong.app.data.*
import com.qianzong.app.ui.glass.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Single source of geometry; outer width includes two 12dp margins. */
val GlassPressKey=SemanticsPropertyKey<Float>("GlassPress")
val GlassScaleXKey=SemanticsPropertyKey<Float>("GlassScaleX")
val GlassScaleYKey=SemanticsPropertyKey<Float>("GlassScaleY")
val MotionProgressKey=SemanticsPropertyKey<Float>("MotionProgress")
object BottomDockDefaults {
    val MaxWidth=324.dp
    val VisibleMaxWidth=300.dp
    val Height=52.dp
    val ItemHeight=48.dp
    val SelectionHeight=40.dp
    val SelectionInset=6.dp
    val PressOutset=2.dp
    const val ReleaseDuration=280
    val IconSize=24.dp
    val Gap=10.dp
    val MaterialHeight=54.dp
    val BottomSpace: Dp
        @Composable get() = when {
            WindowInsets.navigationBars.getBottom(LocalDensity.current)==0 -> 20.dp
            WindowInsets.tappableElement.getBottom(LocalDensity.current)>0 -> 8.dp
            else -> 2.dp
        }
    val TopSpace=10.dp
    val Margin=12.dp
    val HiddenDistance=112.dp
    val ContentClearance=110.dp
    val OuterPadding: PaddingValues
        @Composable get() = PaddingValues(start=Margin,end=Margin,top=TopSpace,bottom=BottomSpace)
}
@Composable fun AppBottomDock(selected: Int,onSelect: (Int)->Unit,onAdd: ()->Unit,settings: Settings,backdrop: Backdrop,hidden:Boolean,modifier:Modifier=Modifier,effectsAllowed:Boolean=true) {
    if(settings.style==AppStyle.MIUIX) {
        MiuixBottomDock(selected,onSelect,onAdd,hidden,modifier)
        return
    }
    val tr=LocalStrings.current
    val d=BottomDockDefaults
    val inset=WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val offset by animateDpAsState(if(hidden) d.HiddenDistance+inset else 0.dp,tween(if(LocalMotionEnabled.current) 220 else 0),label="dockOffset")
    val density=LocalDensity.current
    val glass=settings.style==AppStyle.GLASS && settings.effects && effectsAllowed && LocalMotionEnabled.current && Build.VERSION.SDK_INT>=33
    val motionEnabled=LocalMotionEnabled.current
    val material=settings.style==AppStyle.MATERIAL
    val height=if(material) d.MaterialHeight else d.Height
    val surface=MaterialTheme.colorScheme.surfaceContainer
    val tint=MaterialTheme.colorScheme.surface.copy(alpha=0.16f)
    val actionColor=if(glass) {if(MaterialTheme.colorScheme.surface.luminance()>.5f) Color(0xFF0088FF) else Color(0xFF0091FF)} else MaterialTheme.colorScheme.primary
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    val currentSelected by rememberUpdatedState(selected)
    val selectTab by rememberUpdatedState(onSelect)
    fun Modifier.capsule():Modifier = if(glass) drawBackdrop(backdrop,shape={CircleShape},effects={ vibrancy(); if(settings.blur>0) blur(settings.blur.dp.toPx()); lens(10.dp.toPx(),18.dp.toPx()) },onDrawSurface={drawRect(tint)}) else shadow(8.dp,CircleShape).background(surface,CircleShape)
    Row(modifier.widthIn(max=d.MaxWidth).offset { IntOffset(0,with(density){offset.roundToPx()}) }.navigationBarsPadding().padding(d.OuterPadding).fillMaxWidth().testTag("bottomDock").then(if(hidden) Modifier.clearAndSetSemantics {} else Modifier),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(d.Gap)) {
        BoxWithConstraints(Modifier.weight(1f).height(height).testTag("dockCapsule")) {
            val horizontal=if(settings.style==AppStyle.GLASS) 4.dp else 6.dp
            val itemWidth=(maxWidth-horizontal*2)/3
            val itemPx=with(density){itemWidth.toPx()}
            val horizontalPx=with(density){horizontal.toPx()}
            val selectionColor=MaterialTheme.colorScheme.primaryContainer
            val labels=listOf(tr("nav_ledger"),tr("nav_statistics"),tr("nav_assets"))
            val icons=if(material) MiuixAppIcons.destinations else listOf(Icons.Outlined.ReceiptLong,Icons.Outlined.BarChart,Icons.Outlined.AccountBalanceWallet)
            val gesture=Modifier.pointerInput(settings.style,itemPx,hidden,glass) {
                if(settings.style==AppStyle.GLASS && !glass && !hidden) dockDragGesture(
                    onPreview={startX,deltaX->
                        val startIndex=((startX-horizontalPx)/itemPx).toInt().coerceIn(0,2)
                        dragPosition=(startIndex+deltaX/itemPx).coerceIn(0f,2f)
                    },
                    onCommit={selectTab((dragPosition?:currentSelected.toFloat()).roundToInt())},
                    onCancel={dragPosition=null},onRelease={dragPosition=null}
                )
            }
            val tabs: @Composable () -> Unit = {
            Row(Modifier.fillMaxSize().then(gesture).padding(horizontal=horizontal).selectableGroup(),verticalAlignment=Alignment.CenterVertically) {
            labels.forEachIndexed { i,label ->
                val interaction=remember { MutableInteractionSource() }
                val pressAlpha=remember { Animatable(0f) }
                LaunchedEffect(interaction) {
                    // Observe events rather than a Boolean: even a down/up within one frame fades out.
                    interaction.interactions.collectLatest { event ->
                        when(event) {
                            is PressInteraction.Press -> pressAlpha.snapTo(1f)
                            is PressInteraction.Release, is PressInteraction.Cancel -> {
                                if(event is PressInteraction.Release && pressAlpha.value==0f) pressAlpha.snapTo(1f)
                                pressAlpha.animateTo(0f,tween(d.ReleaseDuration))
                            }
                        }
                    }
                }
                val iconColor by animateColorAsState(if(selected==i) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,tween(260),label="dockIconColor")
                Box(Modifier.weight(1f).height(d.ItemHeight).selectable(selected==i,interactionSource=interaction,indication=null,role=Role.Tab,onClick={if(!hidden) onSelect(i)}).testTag("tab$i"),contentAlignment=Alignment.Center) {
                    Box(Modifier.fillMaxWidth().padding(horizontal=d.SelectionInset-d.PressOutset).height(d.SelectionHeight+d.PressOutset*2).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha=.14f*pressAlpha.value),CircleShape)
                        .testTag("dockPress$i").semantics { this[MotionProgressKey]=pressAlpha.value })
                    Icon(icons[i],label,Modifier.size(d.IconSize),tint=iconColor)
                }
            }
            }
            }
            if(glass) {
                CompositionLocalProvider(LocalMailGlassSettings provides MailGlassSettings(blurRadius=settings.blur)) {
                    LiquidBottomTabs({currentSelected},onSelect,backdrop,3,Modifier.fillMaxSize(),selectionEnabled=!hidden) {
                        labels.forEachIndexed {i,label->
                            val sampling=LocalGlassTabSampling.current
                            val scale=LocalLiquidBottomTabScale.current
                            val interaction=remember {MutableInteractionSource()}
                            val pressAlpha=remember {Animatable(0f)}
                            LaunchedEffect(interaction) {
                                interaction.interactions.collectLatest {event->
                                    when(event) {
                                        is PressInteraction.Press->pressAlpha.snapTo(1f)
                                        is PressInteraction.Release,is PressInteraction.Cancel->{
                                            if(event is PressInteraction.Release && pressAlpha.value==0f) pressAlpha.snapTo(1f)
                                            pressAlpha.animateTo(0f,tween(d.ReleaseDuration))
                                        }
                                    }
                                }
                            }
                            val light=MaterialTheme.colorScheme.surface.luminance()>.5f
                            val accent=if(light) Color(0xFF0088FF) else Color(0xFF0091FF)
                            // Mail colors only the icon captured under the moving lens blue.
                            // The physical row stays neutral, so dragging does not leave two blue tabs.
                            val color=MaterialTheme.colorScheme.onSurface
                            Box(Modifier.weight(1f).height(d.ItemHeight)
                                .then(if(sampling) Modifier else Modifier.selectable(selected==i,interactionSource=interaction,indication=null,role=Role.Tab,onClick={if(!hidden) onSelect(i)}).testTag("tab$i"))
                                .graphicsLayer {scaleX=scale();scaleY=scale()},contentAlignment=Alignment.Center) {
                                if(!sampling) Box(Modifier.fillMaxWidth().padding(horizontal=d.SelectionInset-d.PressOutset)
                                    .height(d.SelectionHeight+d.PressOutset*2).clip(CircleShape)
                                    .background(accent.copy(alpha=.14f*pressAlpha.value),CircleShape)
                                    .testTag("dockPress$i").semantics {this[MotionProgressKey]=pressAlpha.value})
                                Icon(icons[i],if(sampling) null else label,Modifier.size(d.IconSize),tint=color)
                            }
                        }
                    }
                }
            } else {
                val animatedPosition by animateFloatAsState(dragPosition?:selected.toFloat(),tween(if(dragPosition!=null) 70 else 300,easing=FastOutSlowInEasing),label="dockSelectionPosition")
                val position=if(motionEnabled) animatedPosition else dragPosition?:selected.toFloat()
                Box(Modifier.fillMaxSize().capsule())
                Box(Modifier.offset {IntOffset(with(density){(horizontal+d.SelectionInset+itemWidth*position).roundToPx()},with(density){((height-d.SelectionHeight)/2).roundToPx()})}
                    .width(itemWidth-d.SelectionInset*2).height(d.SelectionHeight).clip(CircleShape)
                    .background(selectionColor,CircleShape).testTag("dockIndicator"))
                tabs()
            }
        }
        if(glass) CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
            GlassAction(onAdd,Modifier.size(d.Height).testTag("addEntry"),primary=true,contentPadding=PaddingValues(0.dp),shape=CircleShape) {
                Icon(Icons.Outlined.Add,tr("add_entry"),Modifier.size(d.IconSize))
            }
        } else Box(Modifier.size(height).capsule().clip(CircleShape).background(actionColor).clickable(role=Role.Button,onClick={if(!hidden) onAdd()}).testTag("addEntry"),contentAlignment=Alignment.Center) {Icon(if(material) MiuixAppIcons.add else Icons.Outlined.Add,tr("add_entry"),Modifier.size(d.IconSize),tint=MaterialTheme.colorScheme.onPrimary)}
    }
}
