package com.qianzong.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class AboutPageUiTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun aboutLicensesPrivacyAndSponsorshipWorkInAllThemes() {
        val style=mutableStateOf(AppStyle.MATERIAL)
        rule.setContent {QianZongTheme(Settings(style=style.value,language="zh-CN",appearance="深色",dynamicColor=false)) {AboutPages(onClose={})}}
        AppStyle.entries.forEach {current->
            rule.runOnIdle {style.value=current}
            rule.onNodeWithText("V${BuildConfig.VERSION_NAME}").assertExists()
            snapshot("${current.name}-home")
            rule.onNodeWithTag("about_sponsor").performScrollTo().performClick()
            rule.onNodeWithTag("sponsorQr-0").performScrollTo().performClick()
            rule.onAllNodesWithText(sponsorshipWallets.first().second,useUnmergedTree=true).onLast().assertExists()
            snapshot("${current.name}-qr")
            androidx.test.espresso.Espresso.pressBack()
            back()
            rule.onNodeWithTag("about_privacy").performScrollTo().performClick()
            rule.onNodeWithText("2026-12-01",substring=true).assertExists()
            snapshot("${current.name}-privacy")
            back()
            rule.onNodeWithTag("about_licenses").performScrollTo().performClick()
            rule.onNodeWithTag("license-MaterialKolor-MIT.txt").performScrollTo().performClick()
            rule.onNodeWithText("MIT License",substring=true).assertExists()
            back();back()
            rule.onNodeWithTag("about_app_license").performScrollTo().performClick()
            rule.onNodeWithText("MIT License",substring=true).assertExists()
            back()
            rule.onNodeWithTag("about_github").performScrollTo()
        }
    }
    private fun back() {rule.onNodeWithTag("aboutBack").performClick();rule.waitForIdle()}
    private fun snapshot(name:String) {
        rule.waitForIdle()
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val folder=File(context.getExternalFilesDir(null),"about-1.0.0").apply {mkdirs()}
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().let {bitmap->
            File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
    }
}
