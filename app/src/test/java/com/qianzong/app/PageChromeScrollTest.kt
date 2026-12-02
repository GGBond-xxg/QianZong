package com.qianzong.app

import com.qianzong.app.ui.PageChromeScrollPolicy
import org.junit.Assert.*
import org.junit.Test

class PageChromeScrollTest {
    @Test fun unscrollableAndShortContentNeverHideEvenAfterRepeatedDrags() {
        val policy=PageChromeScrollPolicy(52f)
        repeat(20) {
            assertFalse(policy.scroll(0f,false,0f))
            assertFalse(policy.scroll(10f,false,30f))
        }
        assertFalse("Shrinking content reveals controls",policy.scroll(0f,true,30f))
    }
    @Test fun realTravelHidesAndReverseTravelRevealsWithoutTwitching() {
        val policy=PageChromeScrollPolicy(52f)
        assertFalse(policy.scroll(30f,false,1000f))
        assertTrue(policy.scroll(25f,false,1000f))
        assertTrue(policy.scroll(-5f,true,1000f))
        assertTrue(policy.scroll(3f,true,1000f))
        assertTrue(policy.scroll(-30f,true,1000f))
        assertFalse(policy.scroll(-23f,true,1000f))
    }
    @Test fun edgeOverscrollAndSeparateSmallGesturesDoNotAccumulate() {
        val policy=PageChromeScrollPolicy(52f)
        assertFalse(policy.scroll(30f,false,1000f))
        repeat(10) {assertFalse(policy.scroll(0f,false,1000f))}
        policy.reset()
        assertFalse(policy.scroll(30f,false,1000f))
        assertFalse(policy.scroll(0f,true,1000f,atTop=true))
    }
}
