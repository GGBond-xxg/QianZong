package com.qianzong.app

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Offscreen rendering does not claim UiAutomation or interact with the user's screen. */
class BrandIconRenderTest {
    @Test fun brandVectorsRenderWithTransparentCenters() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val folder=File(context.getExternalFilesDir(null),"brand-icons").apply {mkdirs()}
        val size=640
        fun asset(resource:Int):Bitmap {
            val bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
            context.getDrawable(resource)!!.apply {setBounds(0,0,size,size);draw(Canvas(bitmap))}
            return bitmap
        }
        val glass=asset(R.drawable.ic_brand_glass)
        val mono=asset(R.drawable.ic_brand_monochrome)
        for(bitmap in listOf(glass,mono)) {
            assertEquals("The Q's center must stay transparent",0,Color.alpha(bitmap.getPixel(size/2,size/2)))
            assertTrue("The ring must be visible",Color.alpha(bitmap.getPixel(size/2,size/4))>200)
        }
        val color=asset(R.drawable.ic_brand_color)
        for((name,bitmap) in listOf("MIUIX" to color,"MATERIAL" to mono,"GLASS" to glass)) {
            assertEquals("Foreground corners must stay transparent",0,Color.alpha(bitmap.getPixel(0,0)))
            assertEquals("Foreground centers must stay transparent",0,Color.alpha(bitmap.getPixel(size/2,size/2)))
            File(folder,"$name-foreground.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
        color.recycle()
        glass.recycle();mono.recycle()
    }
}
