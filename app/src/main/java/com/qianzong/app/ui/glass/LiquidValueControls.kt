package com.qianzong.app.ui.glass

// Optical geometry and deformation adapted from AndroidLiquidGlass catalog
// LiquidToggle / LiquidSlider, commit eb4a0ea2e17542ea28c2e71088f7dd9acf77aad5 (Apache-2.0).
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as colorLerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.*
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.*
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.*
import com.qianzong.app.ui.*
import com.qianzong.app.ui.glass.utils.DampedDragAnimation
import kotlin.math.roundToInt

val GlassControlPressKey=SemanticsPropertyKey<Float>("GlassControlPress")
val GlassControlFractionKey=SemanticsPropertyKey<Float>("GlassControlFraction")

/** Shared catalog thumb. Its source contains the track and background, never the thumb itself. */
@Composable private fun LiquidValueThumb(animation:DampedDragAnimation,track:Backdrop,slider:Boolean,modifier:Modifier,enabled:Boolean) {
    val source=LocalGlassBackdrop.current
    val settings=LocalSettings.current
    val effects=Build.VERSION.SDK_INT>=33 && settings.effects && LocalEffectsAllowed.current && source!=null
    val motion=LocalMotionEnabled.current && effects && enabled
    val thumb=if(effects) Modifier.drawBackdrop(
        backdrop=rememberCombinedBackdrop(source!!,rememberBackdrop(track) {draw->
            val p=if(motion) animation.pressProgress else 0f
            scale(lerp(2f/3f,if(slider) 1f else .75f,p),lerp(0f,if(slider) 1f else .75f,p)) {draw()}
        }),shape={CircleShape},effects={
            val p=if(motion) animation.pressProgress else 0f
            if(settings.blur>0f) blur((settings.blur*2f/3f).dp.toPx()*(1f-p))
            lens((if(slider) 10f else 5f).dp.toPx()*p,(if(slider) 14f else 10f).dp.toPx()*p,chromaticAberration=true)
        },highlight={
            Highlight.Ambient.copy(width=Highlight.Ambient.width/1.5f,blurRadius=Highlight.Ambient.blurRadius/1.5f,alpha=if(motion) animation.pressProgress else 0f)
        },shadow={Shadow(radius=4.dp,color=Color.Black.copy(alpha=.05f))},innerShadow={
            val p=if(motion) animation.pressProgress else 0f
            InnerShadow(radius=4.dp*p,alpha=p)
        },layerBlock={
            if(motion) {
                val velocity=animation.velocity/(if(slider) 10f else 50f)
                scaleX=animation.scaleX/(1f-(velocity*.75f).coerceIn(-.2f,.2f))
                scaleY=animation.scaleY*(1f-(velocity*.25f).coerceIn(-.2f,.2f))
            }
        },onDrawSurface={drawRect(Color.White.copy(alpha=1f-(if(motion) animation.pressProgress else 0f)))})
        else Modifier.background(Color.White,CircleShape)
    Box(modifier.then(thumb).size(40.dp,24.dp))
}

@Composable fun LiquidToggle(checked:Boolean,onCheckedChange:(Boolean)->Unit,modifier:Modifier=Modifier,enabled:Boolean=true) {
    val light=MaterialTheme.colorScheme.surface.luminance()>.5f
    val accent=if(light) Color(0xFF34C759) else Color(0xFF30D158)
    val trackColor=if(light) Color(0x33787878) else Color(0x5C787880)
    val density=LocalDensity.current
    val direction=if(LocalLayoutDirection.current==LayoutDirection.Ltr) 1f else -1f
    val dragWidth=with(density) {20.dp.toPx()}
    val motion=LocalMotionEnabled.current
    val currentChecked by rememberUpdatedState(checked)
    val currentEnabled by rememberUpdatedState(enabled)
    val select by rememberUpdatedState(onCheckedChange)
    var fraction by remember {mutableFloatStateOf(if(checked) 1f else 0f)}
    var dragging by remember {mutableStateOf(false)}
    var active by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val animation=remember(scope,direction,dragWidth) {DampedDragAnimation(scope,fraction,0f..1f,.001f,1f,1.5f,
        onDragStarted={active=true;dragging=false;fraction=if(currentChecked) 1f else 0f},
        onDragStopped={
            active=false
            val next=if(dragging) fraction>=.5f else !currentChecked
            fraction=if(next) 1f else 0f;updateValue(fraction)
            if(currentEnabled && next!=currentChecked) select(next)
        },onDragCancelled={active=false;fraction=if(currentChecked) 1f else 0f;updateValue(fraction)},
        onDrag={_,delta->dragging=true;fraction=(fraction+direction*delta.x/dragWidth).coerceIn(0f,1f);updateValue(fraction)})}
    LaunchedEffect(checked,enabled) {if(!active) {fraction=if(checked) 1f else 0f;animation.updateValue(fraction)}}
    val track=rememberLayerBackdrop()
    val position=if(motion) animation.progress else fraction
    Box(modifier.size(64.dp,48.dp).graphicsLayer {alpha=if(enabled) 1f else .38f}
        .semantics {
            role=Role.Switch;toggleableState=ToggleableState(checked)
            this[GlassControlPressKey]=animation.pressProgress;this[GlassControlFractionKey]=position
            if(!enabled) disabled()
            onClick {if(enabled) select(!currentChecked);enabled}
        }.onKeyEvent {event->
            if(enabled && event.type==KeyEventType.KeyUp && event.key in listOf(Key.Enter,Key.Spacebar,Key.DirectionCenter)) {select(!currentChecked);true} else false
        }.focusable(enabled)
        .then(if(enabled) animation.modifier else Modifier),contentAlignment=Alignment.CenterStart) {
        Box(Modifier.size(64.dp,28.dp).testTag("glassToggleTrack").layerBackdrop(track).clip(CircleShape).drawBehind {drawRect(colorLerp(trackColor,accent,position))})
        LiquidValueThumb(animation,track,false,Modifier.offset {IntOffset(with(density){2.dp.roundToPx()}+(dragWidth*position).roundToInt(),0)}.testTag("glassToggleThumb"),enabled)
    }
}

@Composable fun LiquidSlider(value:Float,onValueChange:(Float)->Unit,valueRange:ClosedFloatingPointRange<Float>,steps:Int,
    onValueChangeFinished:()->Unit,enabled:Boolean,modifier:Modifier=Modifier) {
    require(valueRange.start<valueRange.endInclusive && steps>=0)
    val light=MaterialTheme.colorScheme.surface.luminance()>.5f
    val accent=if(light) Color(0xFF0088FF) else Color(0xFF0091FF)
    val trackColor=if(light) Color(0x33787878) else Color(0x5C787880)
    val direction=if(LocalLayoutDirection.current==LayoutDirection.Ltr) 1f else -1f
    val motion=LocalMotionEnabled.current
    val currentValue by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    val finish by rememberUpdatedState(onValueChangeFinished)
    val canChange by rememberUpdatedState(enabled)
    val span=valueRange.endInclusive-valueRange.start
    fun snap(raw:Float):Float {
        val clamped=raw.coerceIn(valueRange)
        return if(steps==0) clamped else valueRange.start+((clamped-valueRange.start)/span*(steps+1)).roundToInt()*span/(steps+1)
    }
    val track=rememberLayerBackdrop()
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min=48.dp).semantics(mergeDescendants=true) {}.graphicsLayer {alpha=if(enabled) 1f else .38f},contentAlignment=Alignment.CenterStart) {
        val width=constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val scope=rememberCoroutineScope()
        var draft by remember {mutableFloatStateOf(value)}
        var original by remember {mutableFloatStateOf(value)}
        var startX by remember {mutableFloatStateOf(0f)}
        var totalX by remember {mutableFloatStateOf(0f)}
        var dragging by remember {mutableStateOf(false)}
        var active by remember {mutableStateOf(false)}
        fun valueAt(x:Float)=valueRange.start+span*(if(direction>0f) x/width else 1f-x/width).coerceIn(0f,1f)
        val animation=remember(scope,width,direction,valueRange,steps) {DampedDragAnimation(scope,value,valueRange,.001f,1f,1.5f,
            onDragStarted={p->active=true;dragging=false;startX=p.x;totalX=0f;original=currentValue;draft=currentValue},
            onDragStopped={
                active=false
                if(canChange) {val next=snap(if(dragging) draft else valueAt(startX));draft=next;updateValue(next);change(next);finish()}
            },onDragCancelled={active=false;draft=original;updateValue(original);if(canChange) change(original)},
            onDrag={_,delta->
                dragging=true;totalX+=delta.x
                // Preserve the finger's grab offset; taps anywhere on the track jump on release.
                draft=(original+direction*span*totalX/width).coerceIn(valueRange)
                updateValue(draft);if(canChange) change(snap(draft))
            })}
        LaunchedEffect(value) {if(!active) {draft=value;animation.updateValue(value)}}
        val position=if(motion) animation.progress.coerceIn(0f,1f) else ((draft-valueRange.start)/span).coerceIn(0f,1f)
        Box(Modifier.fillMaxWidth().height(48.dp).semantics {
            progressBarRangeInfo=ProgressBarRangeInfo(value,valueRange,steps)
            this[GlassControlPressKey]=animation.pressProgress;this[GlassControlFractionKey]=position
            if(!enabled) disabled()
            setProgress {target->if(enabled) {val next=snap(target);change(next);finish()};enabled}
        }.onKeyEvent {event->
            val sign=when(event.key) {Key.DirectionRight->direction;Key.DirectionLeft->-direction;else->0f}
            if(enabled && sign!=0f && event.type==KeyEventType.KeyDown) {change(snap(currentValue+sign*span/(if(steps>0) steps+1 else 100)));finish();true} else false
        }.focusable(enabled).then(if(enabled) animation.modifier else Modifier),contentAlignment=Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(6.dp).testTag("glassSliderTrack").layerBackdrop(track)) {
                Box(Modifier.fillMaxSize().background(trackColor,CircleShape))
                Box(Modifier.fillMaxWidth(position).height(6.dp).background(accent,CircleShape))
            }
            LiquidValueThumb(animation,track,true,Modifier.offset {
                val thumb=40.dp.toPx()
                IntOffset((-thumb/2f+width*position).coerceIn(-thumb/4f,width-thumb*3f/4f).roundToInt(),0)
            }.testTag("glassSliderThumb"),enabled)
        }
    }
}
