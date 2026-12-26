package com.betermux.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerHardeningTest {

    @Test
    fun sanitizeApkFileName_stripsTraversalAndUnsafeCharacters() {
        assertEquals("BeTermux-v1.0.1.apk", UpdateManager.sanitizeApkFileName("BeTermux-v1.0.1.apk"))
        assertEquals("evil.apk", UpdateManager.sanitizeApkFileName("../../evil.apk"))
        assertEquals("evil.apk", UpdateManager.sanitizeApkFileName("a\\b\\evil.apk"))
        assertEquals(UpdateManager.DEFAULT_APK_NAME, UpdateManager.sanitizeApkFileName(null))
        assertEquals(UpdateManager.DEFAULT_APK_NAME, UpdateManager.sanitizeApkFileName("   "))
        assertEquals(UpdateManager.DEFAULT_APK_NAME, UpdateManager.sanitizeApkFileName(".."))
        assertFalse(UpdateManager.sanitizeApkFileName("bad\u0000../x.apk").contains('\u0000'))
        assertFalse(UpdateManager.sanitizeApkFileName("a/b/c.apk").contains('/'))
    }

    @Test
    fun pickAssetForAbis_prefersExactAbiThenUniversalAndRejectsIncompatible() {
        val arm64 = UpdateManager.ReleaseAsset("BeTermux-v1.2.0-arm64-v8a.apk", "https://example.com/arm64.apk", 100L, "")
        val armeabi = UpdateManager.ReleaseAsset("BeTermux-v1.2.0-armeabi-v7a.apk", "https://example.com/armeabi.apk", 100L, "")
        val universal = UpdateManager.ReleaseAsset("BeTermux-v1.2.0-universal.apk", "https://example.com/uni.apk", 100L, "")

        assertEquals(arm64, UpdateManager.pickAssetForAbis(listOf(universal, arm64, armeabi), listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals(universal, UpdateManager.pickAssetForAbis(listOf(armeabi, universal), listOf("x86_64")))
        assertNull(UpdateManager.pickAssetForAbis(listOf(armeabi), listOf("arm64-v8a")))
    }

    @Test
    fun parseSha256Digest_validatesStrictly() {
        val validHex = "a".repeat(64)
        assertEquals(validHex, UpdateManager.parseSha256Digest("sha256:${validHex.uppercase()}"))
        assertNull(UpdateManager.parseSha256Digest(""))
        assertNull(UpdateManager.parseSha256Digest("sha256:short"))
        assertNull(UpdateManager.parseSha256Digest("md5:$validHex"))
    }

    @Test
    fun formatRateLimitMessage_mentionsRateLimitAndWaitMinutes() {
        val msg = UpdateManager.formatRateLimitMessage(remaining = "0", resetEpochSec = 1_000_600L, nowEpochSec = 1_000_000L)
        assertTrue(msg.contains("rate limit", ignoreCase = true))
        assertTrue(msg.contains("10"))
    }
}
