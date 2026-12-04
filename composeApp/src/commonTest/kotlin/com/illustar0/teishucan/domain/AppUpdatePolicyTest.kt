package com.illustar0.teishucan.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
    fun selectPackage_followsSuffixPriorityWithinTheRequestedVersion() {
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
            UpdateAsset(
                abi = "x86_64",
                name = "TeishuCan-0.1.0-x86_64.apk",
                url = "https://example.com/old-x86_64.apk",
            ),
        )

        fun pick(vararg suffixes: String) = selectPackage(assets, "0.2.0", suffixes.toList())?.name

        assertEquals("TeishuCan-0.2.0-arm64-v8a.apk", pick("arm64-v8a.apk", "armeabi-v7a.apk"))
        assertEquals("TeishuCan-0.2.0-armeabi-v7a.apk", pick("x86_64.apk", "armeabi-v7a.apk"))
        assertEquals("TeishuCan-0.2.0-universal.apk", pick("riscv64.apk", "universal.apk"))
        assertNull(pick("x86_64.apk"))
        assertNull(pick())
    }

    @Test
    fun isUpdateEligible_rejectsVersionCodeDowngrades() {
        val newerManifest = UpdateManifest(version = "0.2.0", versionCode = 1050)
        val downgradedManifest = UpdateManifest(version = "0.2.0", versionCode = 1030)

        assertTrue(isUpdateEligible(newerManifest, installedVersion = "0.1.0", installedVersionCode = 1040))
        assertFalse(isUpdateEligible(downgradedManifest, installedVersion = "0.2.0-dev.1", installedVersionCode = 1040))
    }

    @Test
    fun isValidSha256Hex_requires64HexCharacters() {
        assertTrue(isValidSha256Hex("0123456789abcdef0123456789ABCDEF0123456789abcdef0123456789abcdef"))
        assertFalse(isValidSha256Hex(""))
        assertFalse(isValidSha256Hex("abc123"))
        assertFalse(isValidSha256Hex("zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"))
    }

    @Test
    fun resolveGithubUrl_appliesChannelAndNormalizesProxySlash() {
        val raw = "https://github.com/Illustar0/TeishuCan/releases/latest/download/latest.json"

        assertEquals(raw, resolveGithubUrl(raw, GithubUpdateChannel.Official, ""))
        assertEquals(
            "https://gh.sevencdn.com/$raw",
            resolveGithubUrl(raw, GithubUpdateChannel.Proxy7ed, ""),
        )
        assertEquals(
            "https://mirror.example.com/gh/$raw",
            resolveGithubUrl(raw, GithubUpdateChannel.Custom, "https://mirror.example.com/gh/"),
        )
        assertEquals(
            raw,
            resolveGithubUrl(raw, GithubUpdateChannel.Custom, "http://insecure.example.com"),
        )
    }

    @Test
    fun isValidCustomProxyUrl_acceptsOnlyHttpsBaseUrlsWithoutQueryFragmentOrCredentials() {
        assertTrue(isValidCustomProxyUrl("https://gh.example.com"))
        assertTrue(isValidCustomProxyUrl("https://gh.example.com/prefix/"))
        assertFalse(isValidCustomProxyUrl(""))
        assertFalse(isValidCustomProxyUrl("http://gh.example.com"))
        assertFalse(isValidCustomProxyUrl("https://"))
        assertFalse(isValidCustomProxyUrl("https://gh.example.com/with space"))
        assertFalse(isValidCustomProxyUrl("https://user:pass@gh.example.com"))
        assertFalse(isValidCustomProxyUrl("https://gh.example.com/?url="))
        assertFalse(isValidCustomProxyUrl("https://gh.example.com#section"))
    }
}
