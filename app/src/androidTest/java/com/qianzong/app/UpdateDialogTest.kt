package com.qianzong.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class UpdateDialogTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    private val release=AppRelease("999.0.0",("- 新版日历支持选择年月日，首页与统计独立筛选。\n- Update layout with download progress.\n").repeat(12),"https://github.com/example",100,"a".repeat(64))

    @Test fun threeActionsStayBelowProgressAndDownloadChangesToInstallInAllThemes() {
        var settings by mutableStateOf(Settings(language="zh-CN",dynamicColor=false))
        var state by mutableStateOf(AppUpdateState(release=release,checked=true))
        var confirms=0;var ignores=0;var dismisses=0
        rule.setContent {QianZongTheme(settings) {UpdateDialog(state,{dismisses++},{ignores++},{confirms++})}}
        for(style in AppStyle.entries) {
            rule.runOnIdle {settings=settings.copy(style=style,appearance=if(style==AppStyle.GLASS) "深色" else "浅色");state=AppUpdateState(release=release)}
            rule.onNodeWithTag("confirmUpdate").assertTextContains("更新",substring=true).performClick()
            rule.runOnIdle {state=state.copy(downloading=true,progress=47)}
            rule.onNodeWithTag("confirmUpdate").assertIsNotEnabled()
            rule.onNodeWithTag("ignoreUpdate").assertIsNotEnabled()
            rule.onNodeWithTag("dismissUpdate").assertIsEnabled()
            val progress=rule.onNodeWithTag("updateProgress").getUnclippedBoundsInRoot()
            val actions=rule.onNodeWithTag("updateActions").getUnclippedBoundsInRoot()
            assertTrue(progress.bottom<=actions.top)
            val buttons=listOf("dismissUpdate","ignoreUpdate","confirmUpdate").map {rule.onNodeWithTag(it).assertIsDisplayed().getUnclippedBoundsInRoot()}
            buttons.zipWithNext().forEach {(a,b)->assertTrue(a.right<=b.left);assertEquals(a.top.value,b.top.value,.5f)}
            snapshot("${style.name}-downloading")
            rule.runOnIdle {state=state.copy(downloading=false,progress=100,apk=File("preview.apk"))}
            rule.onNodeWithTag("confirmUpdate").assertTextContains("安装",substring=true).assertIsEnabled().performClick()
            snapshot("${style.name}-install")
            rule.runOnIdle {state=state.copy(apk=null,error="update_network")}
            rule.onNodeWithTag("updateError").assertIsDisplayed()
            rule.onNodeWithTag("confirmUpdate").assertIsEnabled()
            rule.onNodeWithTag("ignoreUpdate").performClick()
            rule.onNodeWithTag("dismissUpdate").performClick()
        }
        rule.runOnIdle {assertEquals(6,confirms);assertEquals(3,ignores);assertEquals(3,dismisses)}
    }

    @Test fun ignoredVersionClearsBadgeButManualChecksCanOfferItAgain() {
        val app=rule.activity.application
        val preferences=app.getSharedPreferences("app-updates",0)
        val previous=preferences.getString("ignored_version",null)
        val vm=AppUpdateViewModel(app,object:GitHubUpdates() {override suspend fun latest()=release})
        val owner=ViewModelStore().apply {put("updates",vm)}
        try {
            rule.runOnIdle {vm.check()}
            rule.waitUntil(5000) {vm.state.value.checked}
            rule.runOnIdle {assertNotNull(vm.state.value.release);vm.ignore();assertNull(vm.state.value.release);vm.check(manual=false)}
            rule.waitUntil(5000) {vm.state.value.checked}
            rule.runOnIdle {assertNull(vm.state.value.release);vm.check()}
            rule.waitUntil(5000) {vm.state.value.checked}
            rule.runOnIdle {assertEquals(release.version,vm.state.value.release?.version)}
        } finally {rule.runOnIdle {owner.clear()};preferences.edit().putString("ignored_version",previous).commit()}
    }

    private fun snapshot(name:String) {
        rule.waitForIdle();android.os.SystemClock.sleep(500)
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"calendar-update").apply {mkdirs()}
        instrumentation.uiAutomation.takeScreenshot().let {bitmap->
            File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
    }
}
