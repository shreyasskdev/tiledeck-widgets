package io.github.shreyasskdev.tiledeck.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateCheckerTest {

    /** The files of release v2.5.1, in GitHub's order. */
    private val release = listOf(
        "app-arm64-v8a-release.apk", "app-armeabi-v7a-release.apk", "app-x86-release.apk", "app-x86_64-release.apk",
    )

    private fun pick(names: List<String>, vararg abis: String) =
        UpdateChecker.pickApkAsset(names.map { GitHubAsset(it, "", 0) }, "tiledeck.apk", abis.toList())?.name

    @Test
    fun `each phone gets the APK built for it`() {
        assertEquals("app-arm64-v8a-release.apk", pick(release, "arm64-v8a", "armeabi-v7a", "armeabi"))
        assertEquals("app-armeabi-v7a-release.apk", pick(release, "armeabi-v7a", "armeabi"))
        assertEquals("app-x86_64-release.apk", pick(release, "x86_64", "x86"))
        assertEquals("app-x86-release.apk", pick(release.reversed(), "x86"))
    }

    @Test
    fun `a single APK for all phones still works`() {
        assertEquals("tiledeck.apk", pick(listOf("tiledeck.apk"), "armeabi-v7a"))
        assertEquals("TileDeck-v3.apk", pick(listOf("TileDeck-v3.apk"), "armeabi-v7a"))
    }

    @Test
    fun `an APK for another kind of phone is never offered`() {
        assertNull(pick(listOf("app-arm64-v8a-release.apk"), "armeabi-v7a"))
    }

    @Test
    fun `the website's latest link gives the version`() {
        assertEquals("v3.0.2", UpdateChecker.tagFromLocation("https://github.com/shreyasskdev/tiledeck-widgets/releases/tag/v3.0.2"))
        assertEquals(null, UpdateChecker.tagFromLocation("https://github.com/shreyasskdev/tiledeck-widgets/releases"))
        assertEquals(null, UpdateChecker.tagFromLocation("https://github.com/login"))
    }
}
