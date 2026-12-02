package com.qianzong.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModelStore
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlinx.coroutines.delay

class AboutPageUiTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun aboutLicensesPrivacyAndSponsorshipWorkInAllThemes() {
        val style=mutableStateOf(AppStyle.MATERIAL)
        var navigationInset=0.dp
        rule.setContent {
            navigationInset=WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            QianZongTheme(Settings(style=style.value,language="zh-CN",appearance="深色",dynamicColor=false)) {AboutPages(onClose={})}
        }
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
            val rootBottom=rule.onRoot().getUnclippedBoundsInRoot().bottom
            assertEquals("Child page scrolls behind system navigation",rootBottom.value,
                rule.onNodeWithTag("aboutScroll").getUnclippedBoundsInRoot().bottom.value,1f)
            rule.onNodeWithText("联系与反馈").performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("aboutScroll").performSemanticsAction(SemanticsActions.ScrollBy) {it(0f,10000f)}
            assertTrue("Last action can scroll above the gesture area",
                rule.onNodeWithText("联系与反馈").getUnclippedBoundsInRoot().bottom<=rootBottom-navigationInset)
            snapshot("${current.name}-privacy")
            rule.onNodeWithTag("aboutScroll").performSemanticsAction(SemanticsActions.ScrollBy) {it(0f,-10000f)}
            back()
            rule.onNodeWithTag("about_licenses").performScrollTo().performClick()
            rule.onNodeWithTag("license-MaterialKolor-MIT.txt").performScrollTo().performClick()
            rule.onNodeWithText("MIT License",substring=true).assertExists()
            back();back()
            rule.onNodeWithTag("about_app_license").performScrollTo().performClick()
            rule.onNodeWithText("MIT License",substring=true).assertExists()
            rule.onNodeWithText("查看完整许可").assertDoesNotExist()
            back()
            rule.onNodeWithTag("about_app_license").assertExists()
            rule.onNodeWithTag("about_github").performScrollTo()
        }
    }
    @Test fun versionChecksInPlaceAndOnlyNewVersionsOpenADialog() {
        val style=mutableStateOf(AppStyle.MATERIAL)
        var requests=0
        var nextVersion="999.0.0"
        val client=object:GitHubUpdates() {
            override suspend fun latest():AppRelease {
                requests++;delay(150)
                if(nextVersion=="error") error("update_network")
                return AppRelease(nextVersion,"测试更新说明","https://github.com/example",123,"a".repeat(64))
            }
        }
        val updates=AppUpdateViewModel(rule.activity.application,client)
        val owner=ViewModelStore().apply {put("updates",updates)}
        try {
            rule.setContent {QianZongTheme(Settings(style=style.value,language="zh-CN",appearance="深色",dynamicColor=false)) {AboutPages(onClose={},updates=updates)}}
            AppStyle.entries.forEachIndexed {index,current->
                rule.runOnIdle {style.value=current}
                rule.onNodeWithTag("about_version").performScrollTo().performClick()
                rule.waitUntil(5000) {updates.state.value.checked}
                rule.onNodeWithTag("dismissUpdate").assertIsDisplayed()
                rule.onNodeWithText("测试更新说明").assertIsDisplayed()
                snapshot("${current.name}-update-dialog")
                rule.onNodeWithTag("dismissUpdate").performClick()
                rule.onNodeWithTag("about_version").assertExists()
                assertEquals(index+1,requests)
            }
            nextVersion=BuildConfig.VERSION_NAME
            rule.onNodeWithTag("about_version").performClick()
            rule.waitUntil(5000) {!updates.state.value.checking&&updates.state.value.checked}
            rule.onNodeWithTag("dismissUpdate").assertDoesNotExist()
            nextVersion="error"
            rule.onNodeWithTag("about_version").performClick()
            rule.waitUntil(5000) {updates.state.value.error!=null}
            rule.onNodeWithTag("dismissUpdate").assertDoesNotExist()
            rule.onNodeWithTag("about_version").assertIsDisplayed()
        } finally {rule.runOnIdle {owner.clear()}}
    }
    private fun back() {rule.onNodeWithTag("aboutBack").performClick();rule.waitForIdle()}
    private fun snapshot(name:String) {
        rule.waitForIdle()
        // Compose's test clock does not advance the platform dialog-window fade.
        android.os.SystemClock.sleep(500)
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val folder=File(context.getExternalFilesDir(null),"about-1.0.1").apply {mkdirs()}
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().let {bitmap->
            File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
    }
}
