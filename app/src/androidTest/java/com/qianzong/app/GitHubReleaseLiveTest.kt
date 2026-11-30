package com.qianzong.app

import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Explicit post-publication smoke check; normal device tests never require GitHub. */
class GitHubReleaseLiveTest {
    @Test fun publishedReleaseIsReadableByTheAndroidUpdater()=runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveGithub")=="true")
        val release=GitHubUpdates().latest()
        assertEquals(BuildConfig.VERSION_NAME,release.version)
        assertTrue(release.size>1_000_000)
        assertEquals(64,release.sha256.length)
        assertFalse(ReleaseParser.newer(release.version,BuildConfig.VERSION_NAME))
    }
}
