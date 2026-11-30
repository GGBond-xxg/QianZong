package com.qianzong.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.qianzong.app.data.*
import java.math.BigDecimal

/** Cash and investments share the same silhouette, spacing and amount typography. */
@Composable fun HoldingRow(asset:Asset,base:String,enabled:Boolean,index:Int=0,count:Int=1,onClick:()->Unit) {
    val tr=LocalStrings.current
    val cash=asset.kind==AssetKind.CASH
    val hasQuantity=!cash && asset.quantity.isNotBlank()
    val hasPrice=hasQuantity && asset.unitPrice.isNotBlank()
    val foreign=asset.currency!=base
    val shape=if(LocalAppStyle.current==AppStyle.MATERIAL) groupShape(index,count) else RoundedCornerShape(16.dp)
    val background=if(LocalAppStyle.current==AppStyle.MATERIAL) Modifier.clip(shape).background(MaterialTheme.colorScheme.surface,shape) else Modifier.joinedSurface(index,count)
    Row(Modifier.fillMaxWidth().testTag("holding-${asset.id}").then(background)
        .clickable(enabled=enabled,onClick=onClick).padding(horizontal=14.dp,vertical=16.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(if(hasPrice) 1.25f else 2.25f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            BasicText(buildAnnotatedString {
                append(if(cash) asset.name else asset.symbol.ifBlank {asset.name}.uppercase())
                if(!cash) withStyle(SpanStyle(fontSize=.7.em,fontWeight=FontWeight.Normal,color=MaterialTheme.colorScheme.onSurfaceVariant)) {
                    append(" | ${tr.label(assetMarket(asset))}")
                }
            },maxLines=1,autoSize=TextAutoSize.StepBased(minFontSize=11.sp,maxFontSize=16.sp,stepSize=1.sp),
                style=MaterialTheme.typography.bodyMedium.copy(fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.onSurface))
            if(hasQuantity) {
                val unit=if(asset.category=="贵金属") " ${tr.label(if(asset.metalUnit=="gram") "克" else "金衡盎司")}" else ""
                Text(tr("holding_quantity",compactDecimal(asset.quantity)+unit),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            } else if(foreign) AssetNumber(compactDecimal(decimal(asset.rate,8)),base,secondary=true,align=TextAlign.Start)
        }
        if(hasPrice) Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            AssetNumber(compactDecimal(asset.unitPrice),asset.currency,large=!foreign,align=TextAlign.Center)
            if(foreign) AssetNumber(compactDecimal(decimal(asset.rate,8)),base,secondary=true,align=TextAlign.Center)
        }
        Column(Modifier.weight(if(cash) 1.75f else 1.25f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            AssetAmount(asset.amount,asset.currency,large=!foreign)
            if(foreign) AssetAmount(asset.baseAmount,base,secondary=true)
        }
    }
}

private fun compactDecimal(value:String):String=runCatching {BigDecimal(value).stripTrailingZeros().toPlainString()}.getOrDefault(value)

@Composable fun AssetAmount(amount:Long,currency:String,secondary:Boolean=false,large:Boolean=false,align:TextAlign=TextAlign.End) =
    AssetNumber(decimal(amount,decimals(currency)),currency,secondary,large,align)

@Composable private fun AssetNumber(number:String,currency:String,secondary:Boolean=false,large:Boolean=false,align:TextAlign=TextAlign.End) {
    BasicText(buildAnnotatedString {
        append(number)
        withStyle(SpanStyle(fontSize=.7.em,fontWeight=FontWeight.Normal)) {append(" $currency")}
    },Modifier.fillMaxWidth(),maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis,
        autoSize=TextAutoSize.StepBased(minFontSize=11.sp,maxFontSize=if(secondary) 13.sp else if(large) 18.sp else 16.sp,stepSize=1.sp),
        style=MaterialTheme.typography.bodyMedium.copy(textAlign=align,
            fontWeight=if(secondary) FontWeight.Normal else FontWeight.SemiBold,
            color=if(secondary) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface))
}
