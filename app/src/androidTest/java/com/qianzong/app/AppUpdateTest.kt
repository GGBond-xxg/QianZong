package com.qianzong.app

import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AppUpdateTest {
    private fun release()=JSONObject().put("tag_name","v1.0.1").put("body","Release notes")
        .put("assets",JSONArray().put(JSONObject().put("name","qianzong-1.0.1.apk")
            .put("browser_download_url","${ProjectLinks.REPOSITORY}/releases/download/v1.0.1/qianzong-1.0.1.apk")
            .put("size",1234).put("digest","sha256:"+"a".repeat(64))))
    private fun rejects(value:JSONObject) {assertTrue(runCatching {ReleaseParser.parse(value)}.isFailure)}
    @Test fun versionsUseNumericComponentsAndRejectPrereleases() {
        assertTrue(ReleaseParser.newer("v1.0.10","1.0.9"))
        assertTrue(ReleaseParser.newer("1.0.0","0.1.26"))
        assertFalse(ReleaseParser.newer("1.0.0","1.0.0"))
        assertFalse(ReleaseParser.newer("0.99.99","1.0.0"))
        assertNull(ReleaseParser.version("v1.0.1-rc1"))
        assertNull(ReleaseParser.version("999999999999999999999999.0.0"))
    }
    @Test fun requiresOfficialApkCompleteChecksumAndBoundedSize() {
        assertEquals("1.0.1",ReleaseParser.parse(release()).version)
        rejects(release().put("draft",true));rejects(release().put("prerelease",true))
        rejects(release().put("assets",JSONArray()))
        listOf("browser_download_url" to "https://example.com/app.apk", "digest" to "", "size" to 0, "size" to 150_000_001).forEach {(key,value)->
            val json=release();json.getJSONArray("assets").getJSONObject(0).put(key,value);rejects(json)
        }
    }
    @Test fun rejectsUntrustedRedirectsAndDowngrades() {
        assertTrue(ReleaseParser.validDownloadHost("https://release-assets.githubusercontent.com/path?token=abc"))
        listOf("http://github.com/a","https://github.com.evil.test/a","https://user@github.com/a","https://github.com:444/a","file:///tmp/app.apk").forEach {assertFalse(it,ReleaseParser.validDownloadHost(it))}
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(runCatching {GitHubUpdates().validateApk(context,File(context.applicationInfo.sourceDir),BuildConfig.VERSION_NAME)}.isFailure)
        assertTrue(runCatching {GitHubUpdates().validateApk(context,File(context.cacheDir,"missing.apk"),"1.0.1")}.isFailure)
    }
}
