package com.qianzong.app

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

/** HyperOS can reject ActivityScenario's background start despite instrumentation privileges.
 * Bring our launcher forward through the shell first; no device permission is changed. */
class ForegroundActivityRule : ExternalResource() {
    override fun before() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val command="am start -W -n ${instrumentation.targetContext.packageName}/com.qianzong.app.MainActivity --ez skipAutoRefresh true"
        val descriptor=instrumentation.uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use {it.readBytes()}
    }
}
