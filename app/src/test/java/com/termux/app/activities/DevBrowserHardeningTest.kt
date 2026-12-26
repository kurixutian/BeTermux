package com.termux.app.activities

import com.termux.app.activities.browser.ConsoleLogBuffer
import com.termux.app.activities.browser.ConsoleLogSeverity
import com.termux.app.activities.browser.MAX_CONSOLE_LOGS
import com.termux.app.activities.browser.isAllowedExternalScheme
import com.termux.app.activities.browser.isPrivateOrLoopbackIpv4
import com.termux.app.activities.browser.sanitizeIntentFallbackUrl
import com.termux.app.activities.browser.shouldAllowFileAccess
import com.termux.app.activities.browser.shouldAttachDevToolsBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DevBrowserHardeningTest {

    @Test
    fun isLocalDevUrl_rejectsNullBlankAndSpoofedHosts() {
        assertFalse(isLocalDevUrl(null))
        assertFalse(isLocalDevUrl(""))
        assertFalse(isLocalDevUrl("   "))
        assertFalse(isLocalDevUrl("javascript://localhost/alert(1)"))
        assertFalse(isLocalDevUrl("file:///etc/passwd"))
        assertFalse(isLocalDevUrl("http://192.168.evil.com"))
        assertFalse(isLocalDevUrl("https://localhost.evil.com"))
        assertFalse(isLocalDevUrl("https://example.com"))

        assertTrue(isLocalDevUrl("http://localhost:3000"))
        assertTrue(isLocalDevUrl("http://127.0.0.1:5173/app"))
        assertTrue(isLocalDevUrl("http://192.168.1.42:8080"))
        assertTrue(isLocalDevUrl("http://10.0.2.2:8000"))
        assertTrue(isLocalDevUrl("http://[::1]:3000"))
    }

    @Test
    fun isPrivateOrLoopbackIpv4_validatesOctetsStrictly() {
        assertTrue(isPrivateOrLoopbackIpv4("127.0.0.1"))
        assertTrue(isPrivateOrLoopbackIpv4("10.0.0.5"))
        assertTrue(isPrivateOrLoopbackIpv4("172.16.0.1"))
        assertTrue(isPrivateOrLoopbackIpv4("192.168.100.1"))
        assertFalse(isPrivateOrLoopbackIpv4("172.32.0.1"))
        assertFalse(isPrivateOrLoopbackIpv4("192.168.999.1"))
        assertFalse(isPrivateOrLoopbackIpv4("8.8.8.8"))
    }

    @Test
    fun consoleLogBuffer_capsAtMaxEntriesWithMonotonicIds() {
        val buffer = ConsoleLogBuffer(maxEntries = MAX_CONSOLE_LOGS)
        val total = MAX_CONSOLE_LOGS + 75
        for (i in 1..total) {
            buffer.add(ConsoleLogSeverity.LOG, "msg-$i")
        }

        val snap = buffer.snapshot()
        assertEquals(MAX_CONSOLE_LOGS, buffer.size)
        assertEquals(MAX_CONSOLE_LOGS, snap.size)
        assertEquals("msg-$total", snap.first().message)
        assertEquals("msg-76", snap.last().message)
        assertTrue(snap.zipWithNext().all { (a, b) -> a.id > b.id })

        buffer.clear()
        assertEquals(0, buffer.size)
        assertTrue(buffer.snapshot().isEmpty())
    }

    @Test
    fun webViewSecurityGuards_lockDownDefaults() {
        assertFalse(shouldAllowFileAccess(null))
        assertFalse(shouldAllowFileAccess("https://example.com"))
        assertTrue(shouldAllowFileAccess("file:///data/data/com.termux/files/home/index.html"))

        assertFalse(shouldAttachDevToolsBridge(jsEnabled = false, inspectMode = true, devToolsOpen = true))
        assertFalse(shouldAttachDevToolsBridge(jsEnabled = true, inspectMode = false, devToolsOpen = false))
        assertTrue(shouldAttachDevToolsBridge(jsEnabled = true, inspectMode = true, devToolsOpen = false))
        assertTrue(shouldAttachDevToolsBridge(jsEnabled = true, inspectMode = false, devToolsOpen = true))

        assertEquals("https://example.com/path", sanitizeIntentFallbackUrl("https://example.com/path"))
        assertNull(sanitizeIntentFallbackUrl("javascript:alert(1)"))
        assertNull(sanitizeIntentFallbackUrl("file:///etc/passwd"))

        assertFalse(isAllowedExternalScheme("https://example.com"))
        assertTrue(isAllowedExternalScheme("mailto:test@example.com"))
        assertFalse(isAllowedExternalScheme("javascript:alert(1)"))
        assertFalse(isAllowedExternalScheme("file:///etc/passwd"))
        assertFalse(isAllowedExternalScheme("content://com.termux.fileprovider/home/x"))
    }
}
