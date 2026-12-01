package com.qianzong.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.qianzong.app.data.AppStyle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Settings use the same title + current value + anchored menu in every theme. */
@Composable fun <T> SettingDropdown(title:String,options:List<Pair<T,String>>,selected:T,onSelect:(T)->Unit,enabled:Boolean=true,tag:String="") {
    val tr=LocalStrings.current
    var open by remember {mutableStateOf(false)}
    var pending by remember {mutableStateOf<Pair<T,Boolean>?>(null)}
    val arrow by animateFloatAsState(if(open) 180f else 0f,tween(180),label="settingArrow")
    LaunchedEffect(pending) {pending?.let {withFrameNanos {};onSelect(it.first);pending=null}}
    if(LocalAppStyle.current==AppStyle.MIUIX) {
        top.yukonga.miuix.kmp.preference.WindowDropdownPreference(
            title=title,items=options.map {tr.label(it.second)},selectedIndex=options.indexOfFirst {it.first==selected}.coerceAtLeast(0),
            enabled=enabled,modifier=Modifier.fillMaxWidth().testTag(tag),
            onSelectedIndexChange={index->options.getOrNull(index)?.first?.let {if(it!=selected) pending=it to true}})
        return
    }
    Row(Modifier.fillMaxWidth().heightIn(min=64.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge)
        Box(Modifier.weight(1.35f)) {
            AppSecondaryButton(onClick={open=true},enabled=enabled,modifier=Modifier.fillMaxWidth().testTag(tag)) {
                Text(tr.label(options.firstOrNull {it.first==selected}?.second.orEmpty()),Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.SemiBold)
                Icon(Icons.Outlined.ExpandMore,null,Modifier.size(20.dp).graphicsLayer {rotationZ=arrow})
            }
            AppOptionsMenu(open,{open=false},options.map {it.first to tr.label(it.second)},selected,{value->open=false;if(value!=selected) pending=value to true})
        }
    }
}

/** An anchored dropdown in all themes. The popup owns its glass sampling layer. */
@Composable fun <T> AppOptionsMenu(open:Boolean,onDismiss:()->Unit,options:List<Pair<T,String>>,selected:T,
    onSelect:(T)->Unit,extraLabel:String?=null,onExtra:()->Unit={},itemContent:(@Composable (T)->Unit)?=null) {
    when(LocalAppStyle.current) {
        AppStyle.MATERIAL -> DropdownMenu(open,onDismiss,Modifier.widthIn(min=220.dp,max=300.dp).heightIn(max=360.dp),
            shape=RoundedCornerShape(18.dp),containerColor=MaterialTheme.colorScheme.surfaceContainer) {
            options.forEach {(value,label)->DropdownMenuItem(text={if(itemContent!=null) itemContent(value) else Text(label)},trailingIcon={if(value==selected) Icon(Icons.Outlined.Check,null)},onClick={onSelect(value)})}
            if(extraLabel!=null) {
                HorizontalDivider()
                DropdownMenuItem(text={Text(extraLabel)},onClick=onExtra,modifier=Modifier.testTag("addCategory"))
            }
        }
        AppStyle.MIUIX -> top.yukonga.miuix.kmp.window.WindowListPopup(show=open,onDismissRequest=onDismiss,maxHeight=360.dp,
            popupModifier=Modifier.widthIn(max=300.dp),enableWindowDim=false) {
            DialogSystemBars()
            top.yukonga.miuix.kmp.basic.ListPopupColumn {
                options.forEachIndexed {index,(value,label)->
                    if(itemContent==null) top.yukonga.miuix.kmp.basic.DropdownImpl(
                        text=label,optionSize=options.size,index=index,isSelected=value==selected,onSelectedIndexChange={onSelect(value)})
                    else AppSecondaryButton({onSelect(value)},Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=4.dp)) {
                        Box(Modifier.weight(1f)) {itemContent(value)}
                        if(value==selected) {Spacer(Modifier.width(8.dp));Icon(Icons.Outlined.Check,null,Modifier.size(20.dp))}
                    }
                }
                if(extraLabel!=null) AppButton(extraLabel,onExtra,Modifier.fillMaxWidth().padding(8.dp).testTag("addCategory"))
            }
        }
        AppStyle.GLASS -> if(open) Popup(popupPositionProvider=remember {GlassMenuPosition()},onDismissRequest=onDismiss,properties=PopupProperties(focusable=true)) {
            ThemeCanvas(Modifier.widthIn(max=300.dp).width(if(itemContent!=null) 300.dp else 260.dp).clip(RoundedCornerShape(24.dp))) {
                Column(Modifier.fillMaxWidth().glassSurface(RoundedCornerShape(24.dp)).heightIn(max=360.dp)
                    .verticalScroll(rememberScrollState()).padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    options.forEach {(value,label)->AppSecondaryButton({onSelect(value)},Modifier.fillMaxWidth()) {
                        if(itemContent!=null) Box(Modifier.weight(1f)) {itemContent(value)}
                        else Text(label,Modifier.weight(1f),color=if(value==selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        if(value==selected) {Spacer(Modifier.width(8.dp));Icon(Icons.Outlined.Check,null,Modifier.size(20.dp))}
                    }}
                    if(extraLabel!=null) AppButton(extraLabel,onExtra,Modifier.fillMaxWidth().testTag("addCategory"))
                }
            }
        }
    }
}

private class GlassMenuPosition:PopupPositionProvider {
    override fun calculatePosition(anchorBounds:IntRect,windowSize:IntSize,layoutDirection:LayoutDirection,popupContentSize:IntSize):IntOffset {
        val x=if(layoutDirection==LayoutDirection.Ltr) anchorBounds.left else anchorBounds.right-popupContentSize.width
        val y=if(anchorBounds.bottom+popupContentSize.height<=windowSize.height) anchorBounds.bottom else anchorBounds.top-popupContentSize.height
        return IntOffset(x.coerceIn(0,(windowSize.width-popupContentSize.width).coerceAtLeast(0)),y.coerceIn(0,(windowSize.height-popupContentSize.height).coerceAtLeast(0)))
    }
}
