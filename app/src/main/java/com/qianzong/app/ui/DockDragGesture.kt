package com.qianzong.app.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange
import kotlin.math.abs

/** Like BondMail: horizontal touch slop, not a long-press timeout. Taps remain child clicks. */
internal suspend fun PointerInputScope.dockDragGesture(
    onDown:()->Unit = {},
    onRelease:()->Unit = {},
    onPreview:(startX:Float,deltaX:Float)->Unit,
    onCommit:()->Unit,
    onCancel:()->Unit,
) = awaitEachGesture {
    val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
    onDown()
    var displacement=Offset.Zero
    var dragging=false
    var completed=false
    try {
        while(true) {
            val change=awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull {it.id==down.id}
            if(change==null || change.isConsumed) break
            if(!change.pressed) {
                if(dragging) {change.consume();onCommit()}
                completed=true
                break
            }
            displacement+=change.positionChange()
            if(!dragging && displacement.getDistance()>viewConfiguration.touchSlop) {
                if(abs(displacement.y)>=abs(displacement.x)) break
                dragging=true
            }
            if(dragging) {
                change.consume()
                onPreview(down.position.x,displacement.x)
            } else {
                val final=awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull {it.id==down.id}
                if(final==null || final.isConsumed) break
            }
        }
    } finally {if(!completed) onCancel();onRelease()}
}
