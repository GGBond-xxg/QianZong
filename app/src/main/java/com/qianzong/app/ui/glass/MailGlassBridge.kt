package com.qianzong.app.ui.glass

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*

// BondMail defaults. Only blur is bound to the existing user setting.
internal data class MailGlassSettings(val blurRadius: Float = 6f, val refractionHeight: Float = 12f,
    val refractionAmount: Float = 24f, val chromaticAberration: Float = 0f)
internal val LocalMailGlassSettings = staticCompositionLocalOf { MailGlassSettings() }
internal val LocalGlassTabSampling = staticCompositionLocalOf { false }

/** Kept in sync with BondMail LiquidGlassTheme.glassDockSurface. */
@Composable internal fun Modifier.glassDockSurface(backdrop: Backdrop, layerBlock: (GraphicsLayerScope.() -> Unit)? = null): Modifier {
    val optics = LocalMailGlassSettings.current
    val light = MaterialTheme.colorScheme.surface.luminance() > .5f
    val container = if(light) Color(0xFFFAFAFA) else Color(0xFF121212)
    val edge = MaterialTheme.colorScheme.onSurface.copy(alpha=if(light) .16f else .22f)
    return drawBackdrop(backdrop, shape={RoundedCornerShape(50)}, effects={
        vibrancy(); blur((optics.blurRadius * 8f / 6f).dp.toPx())
        lens((optics.refractionHeight * 2f).dp.toPx(),optics.refractionAmount.dp.toPx(),
            chromaticAberrationAmount=optics.chromaticAberration)
    },layerBlock=layerBlock,highlight=null,onDrawSurface={drawRect(container.copy(alpha=.4f))})
        .border(1.dp,edge,RoundedCornerShape(50))
}
