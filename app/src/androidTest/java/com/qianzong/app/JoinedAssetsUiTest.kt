package com.qianzong.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.math.abs

class JoinedAssetsUiTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun adjacentAccountsJoinAndRemainIndividuallyClickable() {
        val style=mutableStateOf(AppStyle.GLASS)
        val assets=listOf(
            Asset(id="a",name="银行卡",category="其他资产",amount=200000,currency="CNY",rate=100000000,baseAmount=200000,kind=AssetKind.CASH),
            Asset(id="b",name="港币账户",category="其他资产",amount=100000,currency="HKD",rate=85000000,baseAmount=85000,kind=AssetKind.CASH),
            Asset(id="c",name="VXUS",category="美股",amount=140000,currency="USD",rate=700000000,baseAmount=980000,quantity="18",unitPrice="77.78",market="NASDAQ"),
            Asset(id="d",name="理财",category="其他资产",amount=300000,currency="CNY",rate=100000000,baseAmount=300000))
        var clicked=""
        rule.setContent {
            val settings=Settings(style=style.value,language="zh-CN",appearance="深色",dynamicColor=false)
            QianZongTheme(settings) {ThemeCanvas(Modifier.fillMaxSize()) {
                AssetsScreen(LedgerState(assets=assets,settings=settings,loading=false),onEdit={clicked=it.id},onAdd={},onRefresh={},onLoan={})
            }}
        }
        listOf(AppStyle.GLASS,AppStyle.MIUIX).forEach {current->
            rule.runOnIdle {style.value=current}
            rule.onNodeWithTag("holding-a").performScrollTo()
            rule.onNodeWithTag("holding-b").performScrollTo()
            val a=rule.onNodeWithTag("holding-a").getUnclippedBoundsInRoot()
            val b=rule.onNodeWithTag("holding-b").getUnclippedBoundsInRoot()
            assertTrue(abs(a.bottom.value-b.top.value)<1 || abs(b.bottom.value-a.top.value)<1)
            rule.onNodeWithTag("holding-b").performClick();rule.runOnIdle {assertEquals("b",clicked)}
            val context=InstrumentationRegistry.getInstrumentation().targetContext
            val folder=File(context.getExternalFilesDir(null),"about-1.0.1").apply {mkdirs()}
            val bitmap=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            File(folder,"${current.name}-assets.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
    }
}
