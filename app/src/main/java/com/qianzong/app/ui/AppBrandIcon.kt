package com.qianzong.app.ui

import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import com.qianzong.app.R
import com.qianzong.app.data.AppStyle

/** Transparent in-app mark. Launcher artwork is independent of the app theme. */
@Composable internal fun AppBrandIcon(modifier:Modifier=Modifier) {
    val style=LocalAppStyle.current
    val resource=when(style) {
        AppStyle.MIUIX -> R.drawable.ic_brand_color
        AppStyle.MATERIAL -> R.drawable.ic_brand_monochrome
        AppStyle.GLASS -> R.drawable.ic_brand_glass
    }
    Image(painterResource(resource),null,modifier,
        colorFilter=if(style==AppStyle.MATERIAL) ColorFilter.tint(MaterialTheme.colorScheme.primary) else null)
}
