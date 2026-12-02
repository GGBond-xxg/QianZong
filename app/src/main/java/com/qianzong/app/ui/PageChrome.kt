package com.qianzong.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import android.os.Build
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import com.kyant.backdrop.backdrops.*
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import androidx.compose.ui.graphics.RectangleShape
import com.qianzong.app.data.AppStyle
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

internal val PageHeaderHeight=64.dp
internal val LocalPageTopPadding=compositionLocalOf {0.dp}
internal val LocalPageChrome=compositionLocalOf<PageChromeState?> {null}

/** Shared title geometry; themed foreground branding has no tile or background. */
@Composable internal fun AppPageHeader(title:String,modifier:Modifier=Modifier,onBack:(()->Unit)?=null,
    busy:Boolean=false,backTag:String="pageBack",titleTag:String="pageTitle",actions:@Composable RowScope.()->Unit={}) {
    val glass=LocalAppStyle.current==AppStyle.GLASS
    Row(modifier.fillMaxWidth().height(PageHeaderHeight).padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
        if(onBack!=null) {
            AppIconButton(onBack,Modifier.testTag(backTag),!busy) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack,LocalStrings.current("close"))
            }
            Spacer(Modifier.width(if(glass) 8.dp else 4.dp))
        } else AppBrandIcon(Modifier.size(40.dp).testTag("pageBrand"))
        Text(title,Modifier.weight(1f).padding(start=4.dp,end=8.dp).testTag(titleTag),
            style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
            actions()
            if(busy) AppLoadingIndicator(Modifier.size(24.dp))
        }
    }
}

/** Stable viewport: moving the header never changes a list's scroll range. */
@Composable internal fun PageChromeLayout(chrome:PageChromeState,modifier:Modifier=Modifier,
    header:@Composable ()->Unit,content:@Composable ()->Unit) {
    val progress by animateFloatAsState(if(chrome.hidden) 1f else 0f,
        tween(if(LocalMotionEnabled.current) 220 else 0),label="pageHeaderOffset")
    val style=LocalAppStyle.current
    val effects=LocalSettings.current.effects && LocalEffectsAllowed.current && Build.VERSION.SDK_INT>=33
    val glass=style==AppStyle.GLASS && effects
    val miuix=style==AppStyle.MIUIX && effects
    val capture=glass || miuix
    val statusBarTop=WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val background=LocalGlassBackdrop.current
    val body=rememberLayerBackdrop()
    val surface=MaterialTheme.colorScheme.surface
    val contentSurface=rememberCanvasBackdrop {drawRect(surface)}
    val baseColor=MaterialTheme.colorScheme.background
    val lightSurface=baseColor.luminance()>.5f
    val base=rememberCanvasBackdrop {drawRect(baseColor)}
    val headerBackdrop=if(capture) rememberCombinedBackdrop(base,body) else background
    Box(modifier.clipToBounds()) {
        CompositionLocalProvider(LocalPageChrome provides chrome,LocalPageTopPadding provides statusBarTop+PageHeaderHeight,
            LocalGlassBackdrop provides if(glass) contentSurface else background) {
            // Record only page content, never the header that samples it.
            Box(Modifier.fillMaxSize().nestedScroll(chrome.connection)
                .then(if(capture) Modifier.layerBackdrop(body) else Modifier)) {content()}
        }
        Box(Modifier.fillMaxWidth().graphicsLayer {translationY=-size.height*progress}
            .testTag("pageHeader").then(if(chrome.hidden) Modifier.clearAndSetSemantics {} else Modifier)) {
            CompositionLocalProvider(LocalGlassBackdrop provides headerBackdrop) {
                // The status area and title share one sampling plane. Fade only the material,
                // keeping text and actions crisp, as in BondMail's File Manager-style chrome.
                val material=when {
                    miuix -> Modifier.graphicsLayer {compositingStrategy=CompositingStrategy.Offscreen}
                        .drawWithContent {
                            drawContent()
                            // Light MIUIX washes content out broadly; dark MIUIX keeps a compact edge.
                            val fadeLength=if(lightSurface) 56.dp else 12.dp
                            val fadeStart=(1f-fadeLength.toPx()/size.height.coerceAtLeast(1f)).coerceIn(0f,1f)
                            val mask=if(lightSurface) Brush.verticalGradient(
                                0f to Color.Black,fadeStart to Color.Black,
                                (fadeStart+(1f-fadeStart)*.45f) to Color.Black.copy(alpha=.9f),
                                1f to Color.Transparent)
                            else Brush.verticalGradient(0f to Color.Black,fadeStart to Color.Black,1f to Color.Transparent)
                            drawRect(mask,blendMode=BlendMode.DstIn)
                        }.drawBackdrop(headerBackdrop!!,shape={RectangleShape},effects={blur(20.dp.toPx())},
                            highlight=null,shadow=null,onDrawSurface={
                                drawRect(Brush.verticalGradient(0f to baseColor.copy(alpha=.995f),
                                    .5f to baseColor.copy(alpha=.985f),1f to baseColor.copy(alpha=.96f)))
                            })
                    style==AppStyle.GLASS -> Modifier.glassHeaderSurface()
                    else -> Modifier.background(baseColor)
                }
                Box(Modifier.matchParentSize().then(material))
                Box(Modifier.fillMaxWidth().statusBarsPadding()) {header()}
            }
        }
    }
}

/** BondMail chrome: a continuous transparent material, without a floating card or lens rim. */
@Composable private fun Modifier.glassHeaderSurface():Modifier {
    val shape=RectangleShape
    val source=LocalGlassBackdrop.current
    val settings=LocalSettings.current
    val surface=MaterialTheme.colorScheme.surface
    val dark=surface.luminance()<.5f
    val enabled=settings.effects && LocalEffectsAllowed.current && Build.VERSION.SDK_INT>=33 && source!=null
    val optical=if(enabled) Modifier.drawBackdrop(source!!,shape={shape},effects={
        vibrancy()
        if(settings.blur>0) blur(settings.blur.dp.toPx())
    },highlight=null,shadow=null,onDrawSurface={drawRect(surface.copy(alpha=if(dark) .50f else .40f))})
    else Modifier.background(surface,shape)
    return clip(shape).then(optical)
}

@Composable internal fun rememberPageChromeState():PageChromeState {
    val threshold=with(LocalDensity.current) {52.dp.toPx()}
    return remember(threshold) {PageChromeState(threshold)}
}

internal class PageChromeState(threshold:Float) {
    var hidden by mutableStateOf(false)
        private set
    private val policy=PageChromeScrollPolicy(threshold)
    private var range=0f
    private var atStart=true
    var onScroll:()->Unit={}
    fun reveal() {hidden=false;policy.reset()}
    fun updateBounds(scrollRange:Float,atTop:Boolean) {
        range=scrollRange;atStart=atTop
        if(atTop || policy.isShort(scrollRange)) reveal()
    }
    val connection=object:NestedScrollConnection {
        override fun onPostScroll(consumed:Offset,available:Offset,source:NestedScrollSource):Offset {
            if(consumed.y!=0f) onScroll()
            if(source==NestedScrollSource.UserInput) {
                hidden=policy.scroll(-consumed.y,hidden,range,atStart && consumed.y>=0f)
            }
            return Offset.Zero
        }
        override suspend fun onPostFling(consumed:Velocity,available:Velocity):Velocity {
            policy.reset()
            return Velocity.Zero
        }
    }
}

/** Only real content travel counts; edge drags and short pages keep controls visible. */
internal class PageChromeScrollPolicy(private val threshold:Float) {
    private var distance=0f
    private var direction=0
    fun reset() {distance=0f;direction=0}
    fun isShort(range:Float)=range<threshold
    fun scroll(delta:Float,hidden:Boolean,range:Float,atTop:Boolean=false):Boolean {
        if(atTop || isShort(range)) {reset();return false}
        if(delta==0f) return hidden
        val nextDirection=delta.compareTo(0f)
        if(nextDirection!=direction) distance=0f
        direction=nextDirection
        distance+=delta
        return when {
            !hidden && distance>=threshold -> {reset();true}
            hidden && distance<=-threshold -> {reset();false}
            else -> hidden
        }
    }
}

@Composable internal fun rememberPageListState():LazyListState {
    val state=rememberLazyListState()
    val chrome=LocalPageChrome.current
    val active=LocalMainPageActive.current
    LaunchedEffect(state,chrome,active) {
        if(chrome==null || !active) return@LaunchedEffect
        snapshotFlow {
            val info=state.layoutInfo
            val items=info.visibleItemsInfo
            val canScroll=state.canScrollForward||state.canScrollBackward
            val range=when {
                !canScroll -> 0f
                items.firstOrNull()?.index==0 && items.lastOrNull()?.index==info.totalItemsCount-1 -> {
                    val span=items.last().offset+items.last().size-items.first().offset
                    (span+info.beforeContentPadding+info.afterContentPadding-(info.viewportEndOffset-info.viewportStartOffset)).coerceAtLeast(0).toFloat()
                }
                else -> Float.POSITIVE_INFINITY
            }
            range to !state.canScrollBackward
        }.collect {(range,atTop)->chrome.updateBounds(range,atTop)}
    }
    return state
}

@Composable internal fun ObservePageScroll(state:ScrollState,chrome:PageChromeState) {
    LaunchedEffect(state,chrome) {
        snapshotFlow {state.maxValue.toFloat() to (state.value==0)}
            .collect {(range,atTop)->chrome.updateBounds(range,atTop)}
    }
}
