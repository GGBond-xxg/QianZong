package com.qianzong.app.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

val LocalPageDismiss=staticCompositionLocalOf<((()->Unit)->Unit)> {{it()}}
private val LocalPageActive=staticCompositionLocalOf {true}

/** Keep a covered page mounted, including its scroll/draft/motion state. */
@Composable fun PageLayer(active:Boolean,content:@Composable ()->Unit) {
    CompositionLocalProvider(LocalPageActive provides (LocalPageActive.current && active)) {
        Box(if(active) Modifier else Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
            awaitPointerEventScope {while(true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach {it.consume()}}
        }) {content()}
    }
}
val PageOpeningKey=SemanticsPropertyKey<Float>("PageOpening")
val PageCompletionKey=SemanticsPropertyKey<Float>("PageCompletion")
private val PageOpenEasing=CubicBezierEasing(.20f,.70f,.20f,1f)
private val PageBackEasing=CubicBezierEasing(.20f,0f,0f,1f)

/** BondMail's live Compose cover: prepare a frame, slide in, preview a card, then slide out. */
@Composable fun PredictivePage(busy:Boolean,hasUnsavedChanges:Boolean,onClose:()->Unit,content:@Composable BoxScope.(close:()->Unit)->Unit) {
    val motion=LocalMotionEnabled.current
    val active=LocalPageActive.current
    val opening=remember {Animatable(if(motion) 0f else 1f)}
    val progress=remember {Animatable(0f)}
    val completion=remember {Animatable(0f)}
    var edge by remember {mutableIntStateOf(BackEventCompat.EDGE_LEFT)}
    var deltaY by remember {mutableFloatStateOf(0f)}
    var closing by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val currentClose by rememberUpdatedState(onClose)
    LaunchedEffect(Unit) {
        withFrameNanos { }
        opening.animateTo(1f,tween(if(motion) 260 else 0,easing=PageOpenEasing))
    }
    suspend fun dismiss(action:()->Unit) {
        if(closing) return
        closing=true
        opening.snapTo(1f)
        coroutineScope {
            launch {progress.animateTo(1f,tween(if(motion) 220 else 0,easing=PageBackEasing))}
            completion.animateTo(1f,tween(if(motion) 220 else 0,easing=PageBackEasing))
        }
        action()
    }
    suspend fun requestBack() {
        if(hasUnsavedChanges) {
            progress.animateTo(0f,tween(if(motion) 150 else 0,easing=PageBackEasing))
            deltaY=0f
            currentClose()
        } else dismiss(currentClose)
    }
    PredictiveBackHandler(enabled=active&&!busy&&!closing) {events->
        try {
            var startY:Float?=null
            events.collect {event->
                if(startY==null) startY=event.touchY
                edge=event.swipeEdge
                deltaY=(event.touchY-startY!!)*.15f
                if(motion) progress.snapTo(event.progress.coerceIn(0f,1f))
            }
            requestBack()
        } catch(cancelled:CancellationException) {
            withContext(NonCancellable) {progress.animateTo(0f,tween(if(motion) 150 else 0,easing=PageBackEasing))}
            deltaY=0f
            throw cancelled
        }
    }
    CompositionLocalProvider(LocalPageDismiss provides {action->scope.launch {dismiss(action)};Unit}) {
        // A stationary input boundary also covers the exposed area during page motion.
        Box(Modifier.fillMaxSize().pointerInput(active,closing) {awaitPointerEventScope {
            while(true) {
                val event=awaitPointerEvent(if(!active||closing) PointerEventPass.Initial else PointerEventPass.Main)
                if(!active||closing) event.changes.forEach {it.consume()}
            }
        }}) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val p=progress.value
            val preview=1f-(1f-p)*(1f-p)*(1f-p)
            val finish=completion.value
            scaleX=1f-.10f*preview;scaleY=scaleX
            translationX=if(p>0f||closing) (if(edge==BackEventCompat.EDGE_RIGHT) -1 else 1)*size.width*(.025f*preview+1.05f*finish) else size.width*(1f-opening.value)
            translationY=deltaY.coerceIn(-size.height*.03f,size.height*.03f)*preview*(1f-finish)
            shape=RoundedCornerShape(28.dp*preview);clip=preview>0f
            alpha=if(opening.value==0f) 0f else 1f
        }
            .testTag("editorPage").semantics {
                this[MotionProgressKey]=progress.value
                this[PageOpeningKey]=opening.value
                this[PageCompletionKey]=completion.value
            }) {
            content {if(active&&!busy&&!closing) scope.launch {requestBack()}}
        }
        }
    }
}
