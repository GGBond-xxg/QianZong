package com.qianzong.app.ui

import android.os.SystemClock
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import com.qianzong.app.data.AppStyle
import kotlinx.coroutines.delay

internal val LocalMainPageActive=compositionLocalOf {true}

/** Scroll timestamps do not invalidate composition on every scroll frame. */
internal class PageScrollActivity {
    private var lastScroll=0L
    fun onScroll() {lastScroll=SystemClock.uptimeMillis()}
    fun isIdle()=SystemClock.uptimeMillis()-lastScroll>=300L
}

/** BondMail's retained viewport pattern: only visible pages draw; tab motion runs in layers. */
@Composable internal fun MainTabContent(selectedTab:Int,style:AppStyle,motionEnabled:Boolean,
    scrollActivity:PageScrollActivity,warmupEnabled:Boolean=true,content:@Composable (Int)->Unit) {
    if(style==AppStyle.MATERIAL) {
        AnimatedContent(selectedTab,transitionSpec={
            if(motionEnabled) fadeIn(tween(180,45)) togetherWith fadeOut(tween(90))
            else EnterTransition.None togetherWith ExitTransition.None
        },label="pageTransition") {page ->
            CompositionLocalProvider(LocalMainPageActive provides (page==selectedTab&&warmupEnabled)) {content(page)}
        }
        return
    }
    val retained=remember {mutableStateListOf(selectedTab)}
    val tabs=(retained+selectedTab).distinct().sorted()
    SideEffect {if(selectedTab !in retained) retained.add(selectedTab)}
    LaunchedEffect(selectedTab,warmupEnabled) {
        if(!warmupEnabled) return@LaunchedEffect
        delay(800)
        for(page in 0..2) {
            while(!scrollActivity.isIdle()) delay(300)
            if(page !in retained) {retained.add(page);delay(250)}
        }
    }
    val transition=updateTransition(selectedTab,label="retainedPages")
    val sliding=style==AppStyle.MIUIX
    val direction=if(LocalLayoutDirection.current==LayoutDirection.Rtl) -1f else 1f
    val unsettled=remember {mutableStateListOf<Int>()}
    val moving=transition.isRunning||transition.currentState!=transition.targetState
    val visible=if(moving) (unsettled+transition.currentState+transition.targetState).toSet() else setOf(selectedTab)
    SideEffect {
        if(moving) visible.forEach {if(it !in unsettled) unsettled.add(it)} else unsettled.clear()
    }
    Layout(modifier=Modifier.fillMaxSize().clipToBounds(),content={
        tabs.forEach {page -> key(page) {
            val alpha=transition.animateFloat(transitionSpec={
                if(targetState==page) tween(if(motionEnabled) 180 else 0,if(motionEnabled) 45 else 0)
                else tween(if(motionEnabled) 90 else 0)
            },label="page-$page-alpha") {if(it==page) 1f else 0f}
            val offset=transition.animateFloat(transitionSpec={
                tween(if(motionEnabled&&sliding) 300 else 0,easing=CubicBezierEasing(.05f,.70f,.10f,1f))
            },label="page-$page-offset") {if(it==page) 0f else if(page<it) -1f else 1f}
            val active=page==selectedTab&&warmupEnabled
            Box(Modifier.fillMaxSize().testTag("mainPage$page").graphicsLayer {
                this.alpha=if(sliding) 1f else alpha.value
                translationX=if(sliding) offset.value*size.width*direction else 0f
            }.then(if(active) Modifier else Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
                awaitPointerEventScope {while(true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach {it.consume()}}
            })) {
                CompositionLocalProvider(LocalMainPageActive provides active) {content(page)}
            }
        }}
    }) {measurables,constraints ->
        // Prepare and retain each LazyColumn viewport; unplaced pages cannot draw or receive hits.
        val pages=measurables.map {it.measure(constraints)}
        layout(constraints.maxWidth,constraints.maxHeight) {
            tabs.forEachIndexed {index,page -> if(page in visible) pages[index].place(0,0,zIndex=if(page==selectedTab) 1f else 0f)}
        }
    }
}
