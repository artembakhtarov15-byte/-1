package com.goblinvpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseAssetSelectorTest {
    @Test
    fun selectsPreferredAbiAndMatchingChecksum() {
        val assets = listOf(
            ReleaseAsset("app-armeabi-v7a-release.apk", "https://example.test/armv7.apk"),
            ReleaseAsset("app-armeabi-v7a-release.apk.sha256", "https://example.test/armv7.sha256"),
            ReleaseAsset("app-arm64-v8a-release.apk", "https://example.test/arm64.apk"),
            ReleaseAsset("app-arm64-v8a-release.apk.sha256", "https://example.test/arm64.sha256")
        )

        val selected = selectReleaseApk(assets, listOf("arm64-v8a", "armeabi-v7a"))

        assertEquals("https://example.test/arm64.apk", selected?.apk?.downloadUrl)
        assertEquals("https://example.test/arm64.sha256", selected?.checksum?.downloadUrl)
    }

    @Test
    fun supportsLegacySingleApkReleases() {
        val assets = listOf(ReleaseAsset("Goblin-VPN-0.3.14.apk", "https://example.test/app.apk"))

        val selected = selectReleaseApk(assets, listOf("arm64-v8a"))

        assertEquals("https://example.test/app.apk", selected?.apk?.downloadUrl)
    }

    @Test
    fun doesNotSelectAnApkForAnUnsupportedAbi() {
        val assets = listOf(ReleaseAsset("app-arm64-v8a-release.apk", "https://example.test/app.apk"))

        assertNull(selectReleaseApk(assets, listOf("armeabi-v7a")))
    }
}
