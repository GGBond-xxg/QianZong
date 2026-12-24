package com.qianzong.app.ui

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.materialkolor.PaletteStyle
import com.materialkolor.material3.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.*
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import com.qianzong.app.data.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ColorSchemeMode

val LocalAppStyle = staticCompositionLocalOf { AppStyle.MATERIAL }
val LocalSettings = staticCompositionLocalOf { Settings() }
val LocalEffectsAllowed = staticCompositionLocalOf { true }
val LocalMotionEnabled = staticCompositionLocalOf { true }
val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }
@Composable fun financialIncomeColor() = if(MaterialTheme.colorScheme.surface.luminance()<.5f) Color(0xFF8FD8B1) else Color(0xFF246B4F)
@Composable fun financialExpenseColor() = if(MaterialTheme.colorScheme.surface.luminance()<.5f) Color(0xFFFFB4AB) else Color(0xFFA33D32)

@Composable fun QianZongTheme(settings: Settings, customLabels:Map<String,String> = emptyMap(), content: @Composable () -> Unit) {
    StringsProvider(settings.language,customLabels) { ThemeContent(settings,content) }
}
@Composable private fun ThemeContent(settings:Settings,content:@Composable ()->Unit) {
    val dark = when(settings.appearance) { "深色" -> true; "浅色" -> false; else -> isSystemInDarkTheme() }
    val controller = remember(dark) { ThemeController(if(dark) ColorSchemeMode.Dark else ColorSchemeMode.Light) }
    MiuixTheme(controller = controller) {
        val m = MiuixTheme.colorScheme
        val base = if(dark) darkColorScheme(
            primary=Color(0xFFACD5B8),onPrimary=Color(0xFF173B28),primaryContainer=Color(0xFF244B36),onPrimaryContainer=Color(0xFFD7F0C0),
            secondaryContainer=Color(0xFF334B3C),onSecondaryContainer=Color(0xFFDCEBDD),
            surface=Color(0xFF121713),background=Color(0xFF101510),surfaceContainer=Color(0xFF202921)
        ) else lightColorScheme(
            primary=Color(0xFF386A52),onPrimary=Color.White,primaryContainer=Color(0xFFD9EDC5),onPrimaryContainer=Color(0xFF183C27),
            secondaryContainer=Color(0xFFE0EADB),onSecondaryContainer=Color(0xFF284031),
            surface=Color(0xFFFAFCF6),background=Color(0xFFF3F6EE),surfaceContainer=Color(0xFFE9EFE3)
        )
        val colors = when(settings.style) {
            AppStyle.MATERIAL -> {
                val context=LocalContext.current
                val seed=ThemeColor.entries.find {it.name==settings.themeColor}?:ThemeColor.GREEN
                val custom=remember(seed,dark) {dynamicColorScheme(seedColor=Color(seed.argb),isDark=dark,style=PaletteStyle.TonalSpot,specVersion=ColorSpec.SpecVersion.SPEC_2021)}
                val scheme=if(settings.dynamicColor && Build.VERSION.SDK_INT>=31) {
                    if(dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                } else custom
                // Separate content surfaces from the page, especially in night mode.
                scheme.copy(background=scheme.surfaceContainerLowest,surface=scheme.surfaceContainerHigh)
            }
            AppStyle.MIUIX -> base.copy(
                primary=m.primary,onPrimary=m.onPrimary,primaryContainer=m.primaryContainer,onPrimaryContainer=m.onPrimaryContainer,
                secondary=m.primaryVariant,onSecondary=m.onPrimaryVariant,
                secondaryContainer=m.tertiaryContainer,onSecondaryContainer=m.onTertiaryContainer,
                tertiary=m.primaryVariant,onTertiary=m.onPrimaryVariant,tertiaryContainer=m.tertiaryContainer,onTertiaryContainer=m.onTertiaryContainer,
                surface=m.surfaceContainer,onSurface=m.onSurfaceContainer,background=m.surface,onBackground=m.onSurface,
                surfaceVariant=m.surfaceVariant,surfaceContainer=m.surfaceContainer,surfaceContainerLowest=m.background,
                surfaceContainerLow=m.surfaceContainer,surfaceContainerHigh=m.surfaceContainerHigh,surfaceContainerHighest=m.surfaceContainerHighest,
                onSurfaceVariant=m.onSurfaceVariantSummary,outline=m.outline,outlineVariant=m.dividerLine,
                error=m.error,onError=m.onError,errorContainer=m.errorContainer,onErrorContainer=m.onErrorContainer
            )
            AppStyle.GLASS -> liquidGlassColors(dark)
        }
        val standard=Typography()
        val typography=when(settings.style) {
            AppStyle.MATERIAL -> standard
            AppStyle.MIUIX -> {
                val t=MiuixTheme.textStyles
                fun androidx.compose.ui.text.TextStyle.bridge()=copy(color=Color.Unspecified)
                Typography(displayLarge=t.title1.bridge(),displayMedium=t.title1.bridge(),displaySmall=t.title2.bridge(),
                    headlineLarge=t.title1.bridge(),headlineMedium=t.title2.bridge(),headlineSmall=t.title3.bridge(),
                    titleLarge=t.title2.bridge(),titleMedium=t.title4.bridge(),titleSmall=t.headline1.bridge(),
                    bodyLarge=t.main.bridge(),bodyMedium=t.body1.bridge(),bodySmall=t.body2.bridge(),
                    labelLarge=t.button.bridge(),labelMedium=t.subtitle.bridge(),labelSmall=t.footnote1.bridge())
            }
            AppStyle.GLASS -> standard.copy(headlineLarge=standard.headlineLarge.copy(fontWeight=FontWeight.Bold,letterSpacing=(-.8).sp),
                headlineSmall=standard.headlineSmall.copy(fontWeight=FontWeight.SemiBold),titleLarge=standard.titleLarge.copy(fontWeight=FontWeight.SemiBold))
        }
        CompositionLocalProvider(LocalAppStyle provides settings.style, LocalSettings provides settings) {
            MaterialTheme(colorScheme=colors,typography=typography,content=content)
        }
    }
}

/** Background-only sampling, separate from every glass panel and control. */
@Composable fun ThemeCanvas(modifier:Modifier=Modifier,content:@Composable BoxScope.()->Unit) {
    val backdrop=rememberLayerBackdrop()
    val glass=LocalAppStyle.current==AppStyle.GLASS
    val dark=MaterialTheme.colorScheme.background.luminance()<.5f
    val background=MaterialTheme.colorScheme.background
    Box(modifier) {
        Box(Modifier.matchParentSize().then(if(glass) Modifier.layerBackdrop(backdrop) else Modifier)
            .background(background))
        CompositionLocalProvider(LocalGlassBackdrop provides backdrop,LocalContentColor provides MaterialTheme.colorScheme.onSurface) {content()}
    }
}

@Composable fun Modifier.glassSurface(shape:Shape=RoundedCornerShape(26.dp),emphasis:Boolean=false):Modifier {
    val backdrop=LocalGlassBackdrop.current
    val settings=LocalSettings.current
    val surface=MaterialTheme.colorScheme.surface
    val dark=surface.luminance()<.5f
    val enabled=Build.VERSION.SDK_INT>=33 && settings.effects && LocalEffectsAllowed.current && backdrop!=null
    val optical=if(enabled) Modifier.drawBackdrop(backdrop!!,shape={shape},effects={
        vibrancy()
        if(settings.blur>0) blur((settings.blur*if(emphasis) 16f/6f else 1f).dp.toPx())
        lens((12f*if(emphasis) 20f/12f else 1f).dp.toPx(),(24f*if(emphasis) 1.5f else 1f).dp.toPx(),depthEffect=emphasis)
    },highlight=null,shadow=null,onDrawSurface={drawRect(surface.copy(alpha=if(emphasis) .72f else if(dark) .5f else .4f))})
    else Modifier.background(surface,shape)
    return clip(shape).then(optical).border(1.dp,MaterialTheme.colorScheme.onSurface.copy(alpha=if(dark) .22f else .16f),shape)
}

/** Content remains a quiet solid surface; transparency belongs to navigation and controls. */
@Composable fun Modifier.glassContentSurface(shape:Shape=RoundedCornerShape(26.dp)):Modifier =
    clip(shape).background(MaterialTheme.colorScheme.surface)

@Composable fun AppCard(modifier:Modifier=Modifier,onClick:(()->Unit)?=null,content:@Composable ColumnScope.()->Unit) {
    val body:@Composable ColumnScope.()->Unit={Column(verticalArrangement=Arrangement.spacedBy(12.dp),content=content)}
    when(LocalAppStyle.current) {
        AppStyle.MIUIX -> if(onClick==null) top.yukonga.miuix.kmp.basic.Card(modifier=modifier.fillMaxWidth(),insideMargin=PaddingValues(20.dp),content=body)
            else top.yukonga.miuix.kmp.basic.Card(modifier=modifier.fillMaxWidth(),insideMargin=PaddingValues(20.dp),onClick=onClick,content=body)
        AppStyle.MATERIAL -> {
            val cardModifier=modifier.fillMaxWidth()
            if(onClick==null) Card(modifier=cardModifier,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=RoundedCornerShape(24.dp)) {Column(Modifier.padding(20.dp),content=body)}
            else Card(onClick=onClick,modifier=cardModifier,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=RoundedCornerShape(24.dp)) {Column(Modifier.padding(20.dp),content=body)}
        }
        AppStyle.GLASS -> Column(modifier.fillMaxWidth().glassContentSurface().then(if(onClick!=null) Modifier.clickable(onClick=onClick) else Modifier).padding(20.dp),content=body)
    }
}
@Composable fun HeroCard(compact:Boolean=false,content:@Composable ColumnScope.()->Unit) {
    when(LocalAppStyle.current) {
        AppStyle.MATERIAL -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(if(compact) 16.dp else 24.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
        AppStyle.MIUIX -> top.yukonga.miuix.kmp.basic.Card(modifier=Modifier.fillMaxWidth(),insideMargin=PaddingValues(if(compact) 16.dp else 24.dp)) {Column(verticalArrangement=Arrangement.spacedBy(8.dp),content=content)}
        AppStyle.GLASS -> Column(Modifier.fillMaxWidth().glassContentSurface(RoundedCornerShape(30.dp)).padding(if(compact) 16.dp else 24.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
    }
}
@Composable fun heroTextColor() = if(LocalAppStyle.current==AppStyle.MATERIAL) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
@Composable fun AppButton(text:String,onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true) {
    when(LocalAppStyle.current) {
        AppStyle.MIUIX -> top.yukonga.miuix.kmp.basic.TextButton(text=text,onClick=onClick,modifier=modifier,enabled=enabled,colors=top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary())
        AppStyle.MATERIAL -> Button(onClick=onClick,modifier=modifier.heightIn(min=48.dp),enabled=enabled,shape=RoundedCornerShape(16.dp)) {Text(text)}
        AppStyle.GLASS -> GlassAction(onClick,modifier,enabled,primary=true) {Text(text,fontWeight=FontWeight.SemiBold)}
    }
}
@Composable fun AppSecondaryButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,content:@Composable RowScope.()->Unit) {
    when(LocalAppStyle.current) {
        AppStyle.MATERIAL -> OutlinedButton(onClick=onClick,modifier=modifier.heightIn(min=48.dp),enabled=enabled,shape=RoundedCornerShape(16.dp),content=content)
        AppStyle.MIUIX -> top.yukonga.miuix.kmp.basic.Button(onClick=onClick,modifier=modifier.heightIn(min=48.dp),enabled=enabled) {
            CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onSecondaryVariant,
                LocalTextStyle provides MiuixTheme.textStyles.button.copy(color=Color.Unspecified)) {content()}
        }
        AppStyle.GLASS -> GlassAction(onClick,modifier,enabled,content=content)
    }
}
@Composable fun AppTextButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,content:@Composable RowScope.()->Unit) {
    if(LocalAppStyle.current==AppStyle.MATERIAL) TextButton(onClick=onClick,modifier=modifier,enabled=enabled,content=content)
    else if(LocalAppStyle.current==AppStyle.MIUIX) top.yukonga.miuix.kmp.basic.Button(onClick=onClick,modifier=modifier,enabled=enabled,
        colors=top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(color=Color.Transparent,contentColor=MiuixTheme.colorScheme.primary)) {
        CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.primary,
            LocalTextStyle provides MiuixTheme.textStyles.button.copy(color=Color.Unspecified)) {content()}
    } else GlassAction(onClick,modifier,enabled,content=content)
}
/** All Glass button variants share Mail's optical and elastic interaction. */
@Composable fun GlassAction(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,primary:Boolean=false,
    contentPadding:PaddingValues=PaddingValues(horizontal=18.dp,vertical=12.dp),shape:androidx.compose.ui.graphics.Shape?=null,content:@Composable RowScope.()->Unit) {
    val actionShape=shape?:if(LocalCompactForms.current) RoundedCornerShape(16.dp) else RoundedCornerShape(50)
    val backdrop=LocalGlassBackdrop.current
    val color=if(primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val contentColor=(if(primary) MaterialTheme.colorScheme.onPrimary else color).copy(alpha=if(enabled) 1f else .4f)
    val settings=LocalSettings.current
    val optical=Build.VERSION.SDK_INT>=33 && settings.effects && LocalEffectsAllowed.current && backdrop!=null
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        if(optical) CompositionLocalProvider(com.qianzong.app.ui.glass.LocalMailGlassSettings provides com.qianzong.app.ui.glass.MailGlassSettings(blurRadius=settings.blur)) {
            com.qianzong.app.ui.glass.LiquidButton(onClick,backdrop!!,modifier,enabled=enabled,
                surfaceColor=if(primary) Color.Unspecified else MaterialTheme.colorScheme.surface.copy(alpha=.38f),
                tint=if(primary) color else Color.Unspecified,tintAlpha=if(enabled) 1f else .3f,shape=actionShape,contentPadding=contentPadding,content=content)
        } else Row(modifier.heightIn(min=48.dp).clip(actionShape)
            .background(if(primary) color.copy(alpha=if(enabled) 1f else .3f) else MaterialTheme.colorScheme.surface)
            .border(1.dp,MaterialTheme.colorScheme.outlineVariant,actionShape)
            .clickable(enabled=enabled,role=androidx.compose.ui.semantics.Role.Button,onClick=onClick).padding(contentPadding),
            horizontalArrangement=Arrangement.Center,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,content=content)
    }
}
@Composable fun AppField(value:String,onValueChange:(String)->Unit,label:String,modifier:Modifier=Modifier,keyboardOptions:KeyboardOptions=KeyboardOptions.Default,singleLine:Boolean=true,secret:Boolean=false,supportingText:String?=null) {
    val compact=LocalCompactForms.current
    val transformation=if(secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None
    val field:@Composable ()->Unit={
    when(LocalAppStyle.current) {
        AppStyle.MIUIX -> BoxWithConstraints(Modifier.fillMaxWidth().semantics {}) {
            val measurer=rememberTextMeasurer()
            val margin=top.yukonga.miuix.kmp.basic.TextFieldDefaults.InsideMargin.width*2
            val density=androidx.compose.ui.platform.LocalDensity.current
            val labelWidth=with(density) {(maxWidth-margin).roundToPx().coerceAtLeast(1)}
            val externalLabel=measurer.measure(label,MiuixTheme.textStyles.main.copy(fontWeight=FontWeight.Medium),constraints=Constraints(maxWidth=labelWidth)).lineCount>1
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                // Miuix floating labels share a box with the value; multiline labels need their own space.
                if(externalLabel) Text(label,Modifier.padding(horizontal=16.dp).testTag("externalFieldLabel"),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                top.yukonga.miuix.kmp.basic.TextField(value=value,onValueChange=onValueChange,label=if(externalLabel) "" else label,modifier=modifier.fillMaxWidth(),keyboardOptions=keyboardOptions,visualTransformation=transformation,singleLine=singleLine)
            }
        }
        AppStyle.MATERIAL -> OutlinedTextField(value=value,onValueChange=onValueChange,label=if(label.isBlank()) null else ({Text(label)}),modifier=modifier.fillMaxWidth(),keyboardOptions=keyboardOptions,visualTransformation=transformation,singleLine=singleLine,shape=RoundedCornerShape(16.dp))
        AppStyle.GLASS -> BasicTextField(value,onValueChange,modifier.fillMaxWidth().heightIn(min=if(compact) 56.dp else 64.dp).glassSurface(RoundedCornerShape(16.dp)).padding(if(compact) 14.dp else 16.dp),
            textStyle=MaterialTheme.typography.bodyLarge.copy(color=MaterialTheme.colorScheme.onSurface),keyboardOptions=keyboardOptions,visualTransformation=transformation,singleLine=singleLine,cursorBrush=SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox={inner->Column(verticalArrangement=Arrangement.spacedBy(if(compact) 4.dp else 6.dp)) {if(label.isNotBlank()) Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant);inner()}})
    }
    }
    if(supportingText==null) field() else Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        field()
        Text(supportingText,Modifier.padding(horizontal=16.dp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
