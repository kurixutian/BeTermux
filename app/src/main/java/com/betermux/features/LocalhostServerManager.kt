package com.betermux.features

import android.os.Process
import android.system.Os
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Discovers active localhost development servers from /proc/net/tcp{,6} (with TCP connect fallback)
 * and resolves owning Termux-UID processes so servers can be inspected and stopped.
 */
object LocalhostServerManager {

    data class LocalhostServer(
        val port: Int,
        val pid: Int? = null,
        val processName: String = "localhost",
        val commandLine: String = "",
    ) {
        val displayTitle: String
            get() = if (processName.isNotBlank() && processName != "localhost") {
                ":$port · $processName"
            } else {
                ":$port"
            }

        val isKillable: Boolean
            get() = pid != null && pid > 1 &&
                processName.isNotBlank() &&
                processName != "localhost" &&
                processName != "process"
    }

    internal const val SIGTERM_WAIT_MS = 1500L
    internal const val SIGTERM_POLL_MS = 100L
    private const val SIGKILL_WAIT_MS = 300L
    private const val SIGKILL_POLL_MS = 50L
    private val WHITESPACE_REGEX = Regex("\\s+")

    internal data class ListeningSocket(
        val port: Int,
        val inode: Long,
        val uid: Int,
    )

    val COMMON_DEV_PORTS = listOf(
        3000, 3001, 3002,
        4000, 4173, 4200, 4321,
        5000, 5001, 5173, 5174, 5175,
        8000, 8080, 8081, 8088, 8888,
        9000, 9090,
    )

    private val LOCAL_V6_ADDRS = setOf(
        "00000000000000000000000000000000", // ::
        "00000000000000000000000001000000", // ::1 (little-endian 32-bit words)
        "00000000000000000000000000000001", // ::1 (big-endian)
        "0000000000000000FFFF00000100007F", // ::ffff:127.0.0.1 (LE words)
        "0000000000000000FFFF000000000000", // ::ffff:0.0.0.0
    )

    /**
     * Scan running localhost listening servers. Blocking I/O; run off the main thread.
     */
    @JvmStatic
    fun scanServers(): List<LocalhostServer> {
        val myUid = Process.myUid()
        val myPid = Process.myPid()

        val sockets = ArrayList<ListeningSocket>()
        val seenSocketKeys = HashSet<Pair<Int, Long>>()
        var procReadable = false
        for ((path, isV6) in listOf("/proc/net/tcp" to false, "/proc/net/tcp6" to true)) {
            val file = File(path)
            if (file.canRead()) {
                runCatching {
                    file.bufferedReader().useLines { lines ->
                        procReadable = true
                        for (sock in parseProcNetTcp(lines, isV6)) {
                            if (sock.port in 1024..65535 && (sock.uid < 0 || sock.uid == myUid)) {
                                if (seenSocketKeys.add(sock.port to sock.inode)) {
                                    sockets.add(sock)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (sockets.isNotEmpty()) {
            val inodeMap = mapSocketInodesToProcesses(
                sockets.mapNotNull { it.inode.takeIf { id -> id >= 0L } }.toSet(),
                myPid,
            )
            return mergeListeningServersByPort(sockets, inodeMap, myPid)
        }

        if (procReadable) {
            return emptyList()
        }

        // Fallback when SELinux restricts /proc/net/tcp*: probe common dev ports on loopback
        val openPorts = COMMON_DEV_PORTS.filter { port ->
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress("127.0.0.1", port), 25)
                    true
                }
            } catch (_: Exception) {
                false
            }
        }
        if (openPorts.isEmpty()) return emptyList()

        val candidates = readCandidateProcesses(myPid, myUid)
        return openPorts.sorted().map { port ->
            resolveFallbackAttribution(port, candidates)
        }
    }

    /** Convenience method returning just sorted active port numbers. */
    @JvmStatic
    fun scanPorts(): List<Int> = scanServers().map { it.port }

    /**
     * Terminate a discovered localhost server cleanly (SIGTERM then SIGKILL fallback).
     * Re-verifies process name and UID before signaling to prevent PID-reuse TOCTOU.
     * Never terminates PID <= 1 or the app UI process itself.
     * Blocking up to ~1.8s; invoke off the main thread.
     */
    @JvmStatic
    fun stopServer(server: LocalhostServer): Boolean {
        val target = if (server.pid != null) {
            server
        } else {
            findServerForPort(server.port) ?: return false
        }
        val pid = target.pid ?: return false
        return terminatePid(pid, target.processName, Process.myUid())
    }

    @JvmStatic
    fun stopPort(port: Int): Boolean {
        val target = findServerForPort(port) ?: return false
        val pid = target.pid ?: return false
        return terminatePid(pid, target.processName, Process.myUid())
    }

    private fun findServerForPort(port: Int): LocalhostServer? {
        return scanServers().firstOrNull { it.port == port && it.isKillable }
    }

    private fun terminatePid(pid: Int, expectedProcessName: String, expectedUid: Int): Boolean {
        val myPid = Process.myPid()
        if (pid <= 1 || pid == myPid) return false
        val procDir = File("/proc/$pid")
        return try {
            val initialInfo = readProcInfo(procDir, pid) ?: return false
            val initialUid = readProcUid(procDir)
            if (!verifyProcessIdentity(expectedProcessName, expectedUid, initialInfo.comm, initialInfo.cmdline, initialUid)) {
                return false
            }

            Process.sendSignal(pid, 15) // SIGTERM
            val deadline = System.currentTimeMillis() + SIGTERM_WAIT_MS
            while (procDir.exists()) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0L) break
                Thread.sleep(minOf(SIGTERM_POLL_MS, remaining))
            }

            if (procDir.exists()) {
                val recheckInfo = readProcInfo(procDir, pid)
                val recheckUid = readProcUid(procDir)
                if (recheckInfo == null) {
                    return !procDir.exists()
                }
                if (!verifyProcessIdentity(expectedProcessName, expectedUid, recheckInfo.comm, recheckInfo.cmdline, recheckUid)) {
                    // Original process exited and PID was reused; do not SIGKILL the new process.
                    return true
                }
                Process.sendSignal(pid, 9) // SIGKILL
                val killDeadline = System.currentTimeMillis() + SIGKILL_WAIT_MS
                while (procDir.exists()) {
                    val remaining = killDeadline - System.currentTimeMillis()
                    if (remaining <= 0L) break
                    Thread.sleep(minOf(SIGKILL_POLL_MS, remaining))
                }
            }
            !procDir.exists()
        } catch (_: Throwable) {
            false
        }
    }

    internal fun isLoopbackOrWildcardAddress(addrHexRaw: String, isIpv6: Boolean): Boolean {
        val addrHex = addrHexRaw.uppercase()
        if (!isIpv6) {
            if (addrHex.length != 8 || !addrHex.all { it in '0'..'9' || it in 'A'..'F' }) return false
            return addrHex == "00000000" || addrHex.endsWith("7F")
        }
        if (addrHex.length != 32 || !addrHex.all { it in '0'..'9' || it in 'A'..'F' }) return false
        if (addrHex in LOCAL_V6_ADDRS) return true
        // IPv4-mapped IPv6 ::ffff:a.b.c.d (little-endian 32-bit words on Linux /proc/net/tcp6)
        if (addrHex.startsWith("0000000000000000FFFF0000")) {
            val v4 = addrHex.substring(24)
            return v4 == "00000000" || v4.endsWith("7F")
        }
        // Big-endian fallback for IPv4-mapped IPv6
        if (addrHex.startsWith("00000000000000000000FFFF")) {
            val v4 = addrHex.substring(24)
            return v4 == "00000000" || v4.startsWith("7F")
        }
        return false
    }

    internal fun parseProcNetLine(line: String, isIpv6: Boolean): ListeningSocket? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("sl")) return null
        val cols = trimmed.split(WHITESPACE_REGEX)
        if (cols.size < 10) return null

        // st == 0A means TCP_LISTEN
        if (!cols[3].equals("0A", ignoreCase = true)) return null

        val localParts = cols[1].split(':')
        if (localParts.size != 2) return null
        if (!isLoopbackOrWildcardAddress(localParts[0], isIpv6)) return null

        val port = localParts[1].toIntOrNull(16) ?: return null
        val uid = cols[7].toIntOrNull() ?: -1
        val inode = cols[9].toLongOrNull() ?: -1L
        return ListeningSocket(port = port, inode = inode, uid = uid)
    }

    internal fun parseProcNetTcp(lines: Sequence<String>, isIpv6: Boolean): List<ListeningSocket> {
        val out = ArrayList<ListeningSocket>()
        for (raw in lines) {
            parseProcNetLine(raw, isIpv6)?.let { out.add(it) }
        }
        return out
    }

    internal fun mergeListeningServersByPort(
        sockets: List<ListeningSocket>,
        inodeMap: Map<Long, ProcInfo>,
        myPid: Int,
    ): List<LocalhostServer> {
        return sockets
            .groupBy { it.port }
            .toSortedMap()
            .mapNotNull { (port, portSockets) ->
                val nonSelf = portSockets.mapNotNull { sock ->
                    val info = inodeMap[sock.inode]
                    if (info?.pid == myPid) null else (sock to info)
                }
                if (nonSelf.isEmpty()) return@mapNotNull null
                val bestInfo = nonSelf
                    .mapNotNull { it.second }
                    .sortedWith(
                        compareByDescending<ProcInfo> {
                            it.comm.isNotBlank() && it.comm != "localhost" && it.comm != "process"
                        }
                            .thenByDescending { it.cmdline.isNotBlank() }
                            .thenBy { it.pid },
                    )
                    .firstOrNull()
                LocalhostServer(
                    port = port,
                    pid = bestInfo?.pid,
                    processName = bestInfo?.comm ?: "localhost",
                    commandLine = bestInfo?.cmdline ?: "",
                )
            }
    }

    internal fun parseProcStatusUid(statusText: String): Int? {
        for (line in statusText.lineSequence()) {
            if (line.startsWith("Uid:")) {
                return line.substringAfter("Uid:")
                    .trim()
                    .split(WHITESPACE_REGEX)
                    .firstOrNull()
                    ?.toIntOrNull()
            }
        }
        return null
    }

    internal fun verifyProcessIdentity(
        expectedProcessName: String,
        expectedUid: Int?,
        actualComm: String?,
        actualCmdline: String?,
        actualUid: Int?,
    ): Boolean {
        if (expectedUid != null && expectedUid >= 0) {
            if (actualUid == null || actualUid != expectedUid) return false
        }
        val expected = expectedProcessName.trim()
        if (expected.isEmpty() || expected == "localhost" || expected == "process") {
            return false
        }
        val comm = actualComm?.trim().orEmpty()
        val cmdlineBase = actualCmdline?.trim()
            ?.substringBefore(' ')
            ?.substringAfterLast('/')
            .orEmpty()
        return comm == expected || (cmdlineBase.isNotEmpty() && cmdlineBase == expected)
    }

    internal data class ProcInfo(val pid: Int, val comm: String, val cmdline: String)

    internal fun findMatchingProcessForPort(port: Int, processes: List<ProcInfo>): ProcInfo? {
        val portToken = port.toString()
        val explicitPortRegex = Regex("""(?:^|[\s=:])$portToken(?:$|[\s/])""")
        // Only match a single unambiguous process that explicitly references this port.
        // Never guess unrelated runtimes (node/python/etc.).
        return processes.filter { proc ->
            explicitPortRegex.containsMatchIn(proc.cmdline)
        }.singleOrNull()
    }

    internal fun resolveFallbackAttribution(
        port: Int,
        processes: List<ProcInfo>,
    ): LocalhostServer {
        val match = findMatchingProcessForPort(port, processes)
        return LocalhostServer(
            port = port,
            pid = match?.pid,
            processName = match?.comm ?: "localhost",
            commandLine = match?.cmdline ?: "",
        )
    }

    private fun readCandidateProcesses(myPid: Int, myUid: Int): List<ProcInfo> {
        val procRoot = File("/proc")
        val entries = procRoot.listFiles() ?: return emptyList()
        val list = ArrayList<ProcInfo>()
        for (dir in entries) {
            val pid = dir.name.toIntOrNull() ?: continue
            if (pid == myPid || pid <= 1) continue
            if (!dir.canRead()) continue
            val uid = readProcUid(dir)
            if (myUid >= 0 && uid != null && uid != myUid) continue
            readProcInfo(dir, pid)?.let { list.add(it) }
        }
        return list
    }

    private fun readProcUid(procDir: File): Int? {
        return try {
            val statusFile = File(procDir, "status")
            if (!statusFile.canRead()) return null
            parseProcStatusUid(statusFile.readText())
        } catch (_: Throwable) {
            null
        }
    }

    private fun mapSocketInodesToProcesses(inodes: Set<Long>, myPid: Int): Map<Long, ProcInfo> {
        if (inodes.isEmpty()) return emptyMap()
        val result = HashMap<Long, ProcInfo>()
        val procEntries = File("/proc").listFiles() ?: return result
        for (dir in procEntries) {
            val pid = dir.name.toIntOrNull() ?: continue
            if (pid <= 1) continue
            val fdDir = File(dir, "fd")
            val fds = fdDir.listFiles() ?: continue
            var matchedInfo: ProcInfo? = null
            for (fd in fds) {
                val target = try {
                    Os.readlink(fd.absolutePath)
                } catch (_: Throwable) {
                    continue
                }
                if (target.startsWith("socket:[") && target.endsWith("]")) {
                    val inode = target.substring(8, target.length - 1).toLongOrNull() ?: continue
                    if (inode in inodes) {
                        if (pid == myPid) continue
                        if (matchedInfo == null) {
                            matchedInfo = readProcInfo(dir, pid) ?: ProcInfo(pid, "process", "")
                        }
                        result[inode] = matchedInfo
                    }
                }
            }
        }
        return result
    }

    private fun readProcInfo(procDir: File, pid: Int): ProcInfo? {
        return try {
            val comm = File(procDir, "comm").takeIf { it.canRead() }?.readText()?.trim().orEmpty()
            val rawCmd = File(procDir, "cmdline").takeIf { it.canRead() }?.readBytes()
            val cmdline = rawCmd?.let { bytes ->
                String(bytes).replace('\u0000', ' ').trim()
            }.orEmpty()
            val name = comm.ifBlank {
                cmdline.substringBefore(' ').substringAfterLast('/').ifBlank { "localhost" }
            }
            ProcInfo(pid = pid, comm = name, cmdline = cmdline)
        } catch (_: Throwable) {
            null
        }
    }
}
