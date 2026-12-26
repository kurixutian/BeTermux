package com.betermux.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalhostServerManagerTest {

    @Test
    fun parseProcNetTcp_extractsListeningLoopbackAndAnySockets() {
        val sample = sequenceOf(
            "  sl  local_address rem_address   st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode",
            "   0: 0100007F:0BB8 00000000:0000 0A 00000000:00000000 00:00000000 00000000 10299 0 99812 1 0000000000000000 100 0 0 10 0",
            "   1: 00000000:1435 00000000:0000 0A 00000000:00000000 00:00000000 00000000 10299 0 99813 1 0000000000000000 100 0 0 10 0",
            "   2: 0100007F:1F90 0100007F:C4E2 01 00000000:00000000 00:00000000 00000000 10299 0 99814 1 0000000000000000 100 0 0 10 0",
            "   3: 0F02000A:1F40 00000000:0000 0A 00000000:00000000 00:00000000 00000000 10299 0 99815 1 0000000000000000 100 0 0 10 0",
        )

        val parsed = LocalhostServerManager.parseProcNetTcp(sample, isIpv6 = false)

        assertEquals(2, parsed.size)
        assertEquals(3000, parsed[0].port)
        assertEquals(99812L, parsed[0].inode)
        assertEquals(10299, parsed[0].uid)
        assertEquals(5173, parsed[1].port)
        assertEquals(99813L, parsed[1].inode)
    }

    @Test
    fun parseProcNetTcp6_extractsListeningAnyAndLoopbackV6() {
        val sample = sequenceOf(
            "  sl  local_address                         remote_address                        st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode",
            "   0: 00000000000000000000000000000000:1F90 00000000000000000000000000000000:0000 0A 00000000:00000000 00:00000000 00000000 10299 0 54321 1 00000000 100 0 0 10 0",
            "   1: 00000000000000000000000001000000:1068 00000000000000000000000000000000:0000 0A 00000000:00000000 00:00000000 00000000 10299 0 54322 1 00000000 100 0 0 10 0",
        )

        val parsed = LocalhostServerManager.parseProcNetTcp(sample, isIpv6 = true)

        assertEquals(2, parsed.size)
        assertEquals(8080, parsed[0].port)
        assertEquals(4200, parsed[1].port)
    }

    @Test
    fun findMatchingProcessForPort_prefersExplicitPortMatchOverGenericRuntime() {
        val procs = listOf(
            LocalhostServerManager.ProcInfo(101, "node", "node /data/server.js --port 5173"),
            LocalhostServerManager.ProcInfo(102, "python3", "python3 -m http.server 8000"),
        )

        val match = LocalhostServerManager.findMatchingProcessForPort(8000, procs)
        assertNotNull(match)
        assertEquals(102, match?.pid)
        assertTrue(match?.comm == "python3")
    }

    @Test
    fun isLoopbackOrWildcardAddress_supportsDualStackAndRejectsExternal() {
        assertTrue(LocalhostServerManager.isLoopbackOrWildcardAddress("0100007F", isIpv6 = false)) // 127.0.0.1 LE
        assertTrue(LocalhostServerManager.isLoopbackOrWildcardAddress("0200007F", isIpv6 = false)) // 127.0.0.2 LE
        assertTrue(LocalhostServerManager.isLoopbackOrWildcardAddress("00000000", isIpv6 = false)) // 0.0.0.0
        assertFalse(LocalhostServerManager.isLoopbackOrWildcardAddress("0F02000A", isIpv6 = false)) // 10.0.2.15
        assertFalse(LocalhostServerManager.isLoopbackOrWildcardAddress("ZZZZZZZZ", isIpv6 = false))

        assertTrue(LocalhostServerManager.isLoopbackOrWildcardAddress("00000000000000000000000001000000", isIpv6 = true)) // ::1 LE
        assertTrue(LocalhostServerManager.isLoopbackOrWildcardAddress("00000000000000000000000000000001", isIpv6 = true)) // ::1 BE
        assertTrue(LocalhostServerManager.isLoopbackOrWildcardAddress("0000000000000000FFFF00000100007F", isIpv6 = true)) // ::ffff:127.0.0.1
        assertFalse(LocalhostServerManager.isLoopbackOrWildcardAddress("20010DB8000000000000000000000001", isIpv6 = true))
    }

    @Test
    fun mergeListeningServersByPort_prefersAttributedDualStackEntry() {
        val sockets = listOf(
            LocalhostServerManager.ListeningSocket(port = 5173, inode = 100L, uid = 10299),
            LocalhostServerManager.ListeningSocket(port = 5173, inode = 200L, uid = 10299),
        )
        val inodeMap = mapOf(
            200L to LocalhostServerManager.ProcInfo(420, "node", "node vite --port 5173"),
        )

        val merged = LocalhostServerManager.mergeListeningServersByPort(sockets, inodeMap, myPid = 10)
        assertEquals(1, merged.size)
        assertEquals(5173, merged[0].port)
        assertEquals(420, merged[0].pid)
        assertEquals("node", merged[0].processName)
        assertTrue(merged[0].isKillable)
    }

    @Test
    fun resolveFallbackAttribution_neverGuessesGenericRuntimeWithoutPort() {
        val procs = listOf(
            LocalhostServerManager.ProcInfo(201, "node", "node /app/worker.js"),
            LocalhostServerManager.ProcInfo(202, "python3", "python3 -u script.py"),
        )

        assertNull(LocalhostServerManager.findMatchingProcessForPort(3000, procs))
        val fallback = LocalhostServerManager.resolveFallbackAttribution(3000, procs)
        assertEquals(3000, fallback.port)
        assertNull(fallback.pid)
        assertEquals("localhost", fallback.processName)
        assertFalse(fallback.isKillable)
    }

    @Test
    fun verifyProcessIdentity_rejectsPidReuseByCommOrUidMismatch() {
        assertEquals(10299, LocalhostServerManager.parseProcStatusUid("Name:\tnode\nUid:\t10299\t10299\t10299\t10299\n"))
        assertTrue(
            LocalhostServerManager.verifyProcessIdentity(
                expectedProcessName = "node",
                expectedUid = 10299,
                actualComm = "node",
                actualCmdline = "node vite",
                actualUid = 10299,
            )
        )
        assertFalse(
            LocalhostServerManager.verifyProcessIdentity(
                expectedProcessName = "node",
                expectedUid = 10299,
                actualComm = "python3",
                actualCmdline = "python3 -m http.server 8000",
                actualUid = 10299,
            )
        )
        assertFalse(
            LocalhostServerManager.verifyProcessIdentity(
                expectedProcessName = "node",
                expectedUid = 10299,
                actualComm = "node",
                actualCmdline = "node vite",
                actualUid = 10300,
            )
        )
    }

    @Test
    fun antigravityQuotaBackoff_doublesAndCapsAtMax() {
        assertEquals(120_000L, computePollDelayMs(0))
        assertEquals(240_000L, computePollDelayMs(1))
        assertEquals(480_000L, computePollDelayMs(2))
        assertEquals(1_800_000L, computePollDelayMs(10))
    }
}
