package com.illustar0.teishucan.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdatePolicyTest {
    @Test
    fun isNewerSemVer_handlesStablePrereleaseAndBuildMetadata() {
        assertTrue(isNewerSemVer("0.2.0", "0.1.0"))
        assertTrue(isNewerSemVer("v0.2.0", "0.1.9"))
        assertFalse(isNewerSemVer("0.2.0", "0.2.0"))
        assertFalse(isNewerSemVer("0.2.0", "0.2.0+gabc1234.dirty"))
        assertFalse(isNewerSemVer("0.2.0", "0.3.0-dev.3+gabc1234"))
        assertTrue(isNewerSemVer("0.3.0", "0.3.0-dev.3+gabc1234"))
        assertTrue(isNewerSemVer("0.3.0-dev.10", "0.3.0-dev.2"))
        assertFalse(isNewerSemVer("not-a-version", "0.2.0"))
        assertFalse(isNewerSemVer("0.2.0", ""))
    }

    @Test
    fun selectAssetForAbis_respectsAbiPriorityAndUniversalFallback() {
        val assets = listOf(
            UpdateAsset(
                abi = "armeabi-v7a",
                name = "TeishuCan-0.2.0-armeabi-v7a.apk",
                url = "https://example.com/v7.apk",
            ),
            UpdateAsset(
                abi = "arm64-v8a",
                name = "TeishuCan-0.2.0-arm64-v8a.apk",
                url = "https://example.com/v8.apk",
            ),
            UpdateAsset(
                abi = "universal",
                name = "TeishuCan-0.2.0-universal.apk",
                url = "https://example.com/univ.apk",
            ),
        )

        assertEquals("arm64-v8a", selectAssetForAbis(assets, listOf("arm64-v8a", "armeabi-v7a"))?.abi)
        assertEquals("armeabi-v7a", selectAssetForAbis(assets, listOf("x86_64", "armeabi-v7a"))?.abi)
        assertEquals("universal", selectAssetForAbis(assets, listOf("riscv64"))?.abi)
        assertNull(selectAssetForAbis(emptyList(), listOf("arm64-v8a")))
    }
}
