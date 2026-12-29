package com.example.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Lightweight, RFC-959 + UTF-8 + MLSD compliant local LAN FTP server for "View on PC".
 * Supports Windows File Explorer, macOS Finder, FileZilla, and standard FTP clients.
 */
class LocalFtpServer(
    private val settings: ViewOnPcSettings,
    private val rootDir: File,
    private val bindIpForPasv: String,
    private val onEvent: (PcTransferHistoryEntry) -> Unit,
    private val onFilesystemChanged: (File) -> Unit = {}
) {
    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null
    private val activeSockets = CopyOnWriteArrayList<Socket>()

    @Volatile
    var boundPort: Int = settings.sanitizedPort
        private set

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false

    fun start(): Result<Int> = runCatching {
        require(rootDir.exists() && rootDir.isDirectory) {
            "Thư mục gốc không tồn tại: ${rootDir.absolutePath}"
        }
        val socket = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(settings.sanitizedPort))
        }
        serverSocket = socket
        boundPort = socket.localPort

        val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = serverScope
        acceptJob = serverScope.launch {
            while (isActive && !socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: Exception) {
                    break
                }
                if (activeSockets.size >= MAX_CLIENTS) {
                    runCatching {
                        client.getOutputStream().write("421 Too many connections\r\n".toByteArray(Charsets.US_ASCII))
                        client.close()
                    }
                    continue
                }
                activeSockets.add(client)
                launch {
                    try {
                        handleClient(client)
                    } finally {
                        activeSockets.remove(client)
                        runCatching { client.close() }
                    }
                }
            }
        }
        boundPort
    }

    companion object {
        private const val MAX_CLIENTS = 16
    }

    fun stop() {
        runCatching { acceptJob?.cancel() }
        runCatching { serverSocket?.close() }
        serverSocket = null
        activeSockets.forEach { runCatching { it.close() } }
        activeSockets.clear()
        runCatching { scope?.cancel() }
        scope = null
    }

    private fun resolveCharset(): Charset = runCatching {
        Charset.forName(settings.charsetName)
    }.getOrDefault(Charsets.UTF_8)

    private fun handleClient(client: Socket) {
        client.soTimeout = 180_000
        val clientIp = client.inetAddress?.hostAddress ?: "unknown"
        val charset = resolveCharset()
        val reader = BufferedReader(InputStreamReader(client.getInputStream(), charset))
        val writer = BufferedWriter(OutputStreamWriter(client.getOutputStream(), charset))
        val unixDateFormat = SimpleDateFormat("MMM dd HH:mm", Locale.US)
        val mdtmDateFormat = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        fun send(line: String) {
            writer.write(line)
            writer.write("\r\n")
            writer.flush()
        }

        var authenticated = false
        var pendingUser: String? = null
        var currentVirtualDir = "/"
        var pendingRenameFrom: File? = null
        var restartOffset = 0L
        var pasvServerSocket: ServerSocket? = null
        var activeDataAddress: Pair<String, Int>? = null

        fun closeDataChannel() {
            runCatching { pasvServerSocket?.close() }
            pasvServerSocket = null
            activeDataAddress = null
        }

        fun openDataSocket(): Socket? {
            val pasv = pasvServerSocket
            if (pasv != null && !pasv.isClosed) {
                pasv.soTimeout = 20_000
                return try {
                    pasv.accept()
                } catch (_: Exception) {
                    null
                } finally {
                    runCatching { pasv.close() }
                    pasvServerSocket = null
                }
            }
            val active = activeDataAddress ?: return null
            activeDataAddress = null
            return runCatching {
                Socket(active.first, active.second).apply { soTimeout = 20_000 }
            }.getOrNull()
        }

        fun logEvent(action: String, detail: String) {
            onEvent(
                PcTransferHistoryEntry(
                    id = UUID.randomUUID().toString(),
                    timestampMillis = System.currentTimeMillis(),
                    clientIp = clientIp,
                    protocol = "FTP",
                    action = action,
                    detail = detail
                )
            )
        }

        try {
            send("220 PRO Files FTP Server ready")
            logEvent("Kết nối", "Phiên FTP từ $clientIp")

            while (!client.isClosed) {
                val rawLine = try {
                    reader.readLine()
                } catch (_: SocketTimeoutException) {
                    send("421 Timeout.")
                    break
                } ?: break

                val trimmed = rawLine.trim()
                if (trimmed.isEmpty()) continue
                val spaceIdx = trimmed.indexOf(' ')
                val cmd = (if (spaceIdx >= 0) trimmed.substring(0, spaceIdx) else trimmed).uppercase(Locale.ROOT)
                val arg = if (spaceIdx >= 0) trimmed.substring(spaceIdx + 1).trim() else ""

                when (cmd) {
                    "USER" -> {
                        pendingUser = arg
                        val requirePassword = !settings.anonymousAllowed && !settings.passwordHash.isNullOrBlank()
                        if (!requirePassword) {
                            authenticated = true
                            send("230 Anonymous login ok")
                        } else {
                            send("331 Password required for $arg")
                        }
                    }

                    "PASS" -> {
                        val requirePassword = !settings.anonymousAllowed && !settings.passwordHash.isNullOrBlank()
                        if (!requirePassword) {
                            authenticated = true
                            send("230 Login successful")
                        } else {
                            val expectedUser = settings.username.ifBlank { "profiles" }
                            val userMatches = pendingUser.equals(expectedUser, ignoreCase = false)
                            val passMatches = WifiNetworkUtils.verifyPassword(arg, settings.passwordHash)
                            if (userMatches && passMatches) {
                                authenticated = true
                                send("230 Login successful")
                            } else {
                                authenticated = false
                                send("530 Invalid username or password")
                            }
                        }
                    }

                    "QUIT" -> {
                        send("221 Goodbye")
                        break
                    }

                    "NOOP" -> send("200 OK")

                    "SYST" -> send("215 UNIX Type: L8")

                    "FEAT" -> {
                        writer.write("211-Features:\r\n")
                        writer.write(" UTF8\r\n")
                        writer.write(" SIZE\r\n")
                        writer.write(" MDTM\r\n")
                        writer.write(" REST STREAM\r\n")
                        writer.write(" MLST type*;size*;modify*;\r\n")
                        writer.write(" MLSD\r\n")
                        writer.write(" PASV\r\n")
                        writer.write(" EPSV\r\n")
                        send("211 End")
                    }

                    "OPTS" -> {
                        if (arg.uppercase(Locale.ROOT).startsWith("UTF8")) {
                            send("200 UTF8 mode enabled")
                        } else {
                            send("200 OK")
                        }
                    }

                    "TYPE" -> send("200 Type set to $arg")

                    else -> {
                        if (!authenticated) {
                            send("530 Please login with USER and PASS")
                            continue
                        }
                        when (cmd) {
                            "PWD", "XPWD" -> {
                                val escaped = currentVirtualDir.replace("\"", "\"\"")
                                send("257 \"$escaped\" is current directory")
                            }

                            "CWD" -> {
                                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, arg)
                                if (target != null && target.exists() && target.isDirectory) {
                                    currentVirtualDir = WifiNetworkUtils.toVirtualPath(rootDir, target)
                                    send("250 Directory changed to $currentVirtualDir")
                                } else {
                                    send("550 Directory not found or access denied")
                                }
                            }

                            "CDUP" -> {
                                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, "..")
                                if (target != null && target.exists() && target.isDirectory) {
                                    currentVirtualDir = WifiNetworkUtils.toVirtualPath(rootDir, target)
                                    send("250 Directory changed to $currentVirtualDir")
                                } else {
                                    send("550 Access denied")
                                }
                            }

                            "PASV" -> {
                                closeDataChannel()
                                val dataServer = ServerSocket(0)
                                pasvServerSocket = dataServer
                                val p = dataServer.localPort
                                val ip = resolvePasvIp(client)
                                val ipParts = ip.split('.')
                                if (ipParts.size == 4) {
                                    val p1 = (p shr 8) and 0xFF
                                    val p2 = p and 0xFF
                                    send("227 Entering Passive Mode (${ipParts[0]},${ipParts[1]},${ipParts[2]},${ipParts[3]},$p1,$p2)")
                                } else {
                                    send("227 Entering Passive Mode (127,0,0,1,${(p shr 8) and 0xFF},${p and 0xFF})")
                                }
                            }

                            "EPSV" -> {
                                closeDataChannel()
                                val dataServer = ServerSocket(0)
                                pasvServerSocket = dataServer
                                send("229 Entering Extended Passive Mode (|||${dataServer.localPort}|)")
                            }

                            "PORT" -> {
                                closeDataChannel()
                                val parts = arg.split(',').mapNotNull { it.trim().toIntOrNull() }
                                if (parts.size == 6) {
                                    val host = "${parts[0]}.${parts[1]}.${parts[2]}.${parts[3]}"
                                    val port = (parts[4] shl 8) or parts[5]
                                    activeDataAddress = host to port
                                    send("200 PORT command successful")
                                } else {
                                    send("501 Invalid PORT format")
                                }
                            }

                            "LIST", "NLST", "MLSD" -> {
                                val targetArg = if (arg.startsWith("-")) "" else arg
                                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, targetArg)
                                if (target == null || !target.exists()) {
                                    send("550 Path not found")
                                } else {
                                    send("150 Opening data connection for $cmd")
                                    val dataSock = openDataSocket()
                                    if (dataSock == null) {
                                        send("425 Can't open data connection")
                                    } else {
                                        try {
                                            dataSock.use { sock ->
                                                val out = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), charset))
                                                val files = if (target.isDirectory) {
                                                    target.listFiles()?.sortedWith(
                                                        compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) }
                                                    ).orEmpty()
                                                } else {
                                                    listOf(target)
                                                }
                                                for (entry in files) {
                                                    val line = when (cmd) {
                                                        "NLST" -> entry.name
                                                        "MLSD" -> formatMlsdEntry(entry, mdtmDateFormat)
                                                        else -> formatUnixListEntry(entry, unixDateFormat)
                                                    }
                                                    out.write(line)
                                                    out.write("\r\n")
                                                }
                                                out.flush()
                                            }
                                            send("226 Transfer complete")
                                        } catch (_: Exception) {
                                            send("426 Connection closed; transfer aborted")
                                        }
                                    }
                                }
                            }

                            "SIZE" -> {
                                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, arg)
                                if (target != null && target.exists() && target.isFile) {
                                    send("213 ${target.length()}")
                                } else {
                                    send("550 File not found")
                                }
                            }

                            "MDTM" -> {
                                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, arg)
                                if (target != null && target.exists()) {
                                    send("213 ${formatMdtm(target.lastModified(), mdtmDateFormat)}")
                                } else {
                                    send("550 File not found")
                                }
                            }

                            "REST" -> {
                                val pos = arg.toLongOrNull()
                                if (pos != null && pos >= 0L) {
                                    restartOffset = pos
                                    send("350 Restarting at $pos")
                                } else {
                                    send("501 Invalid restart position")
                                }
                            }

                            "RETR" -> {
                                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, arg)
                                if (target == null || !target.exists() || !target.isFile || !target.canRead()) {
                                    restartOffset = 0L
                                    send("550 File unavailable")
                                } else {
                                    send("150 Opening binary mode data connection for ${target.name}")
                                    val dataSock = openDataSocket()
                                    val skipOffset = restartOffset
                                    restartOffset = 0L
                                    if (dataSock == null) {
                                        send("425 Can't open data connection")
                                    } else {
                                        try {
                                            dataSock.use { sock ->
                                                BufferedInputStream(target.inputStream(), 64 * 1024).use { input ->
                                                    if (skipOffset > 0L) {
                                                        var remaining = skipOffset
                                                        while (remaining > 0L) {
                                                            val skipped = input.skip(remaining)
                                                            if (skipped <= 0L) break
                                                            remaining -= skipped
                                                        }
                                                    }
                                                    val out = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)
                                                    val buffer = ByteArray(64 * 1024)
                                                    while (true) {
                                                        val read = input.read(buffer)
                                                        if (read <= 0) break
                                                        out.write(buffer, 0, read)
                                                    }
                                                    out.flush()
                                                }
                                            }
                                            logEvent("Tải xuống PC", target.name)
                                            send("226 Transfer complete")
                                        } catch (_: Exception) {
                                            send("426 Transfer aborted")
                                        }
                                    }
                                }
                            }

                            "STOR", "APPE" -> {
                                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, arg)
                                if (target == null || target.isDirectory) {
                                    send("550 Invalid target path")
                                } else {
                                    target.parentFile?.mkdirs()
                                    send("150 Ok to send data")
                                    val dataSock = openDataSocket()
                                    restartOffset = 0L
                                    if (dataSock == null) {
                                        send("425 Can't open data connection")
                                    } else {
                                        try {
                                            dataSock.use { sock ->
                                                BufferedInputStream(sock.getInputStream(), 64 * 1024).use { input ->
                                                    BufferedOutputStream(
                                                        java.io.FileOutputStream(target, cmd == "APPE"),
                                                        64 * 1024
                                                    ).use { out ->
                                                        val buffer = ByteArray(64 * 1024)
                                                        while (true) {
                                                            val read = input.read(buffer)
                                                            if (read <= 0) break
                                                            out.write(buffer, 0, read)
                                                        }
                                                        out.flush()
                                                    }
                                                }
                                            }
                                            onFilesystemChanged(target.parentFile ?: rootDir)
                                            logEvent("Tải lên từ PC", target.name)
                                            send("226 Transfer complete")
                                        } catch (_: Exception) {
                                            send("426 Transfer aborted")
                                        }
                                    }
                                }
                            }

                            "DELE" -> {
                                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, arg)
                                if (target != null && target.exists() && target.isFile && target.delete()) {
                                    onFilesystemChanged(target.parentFile ?: rootDir)
                                    logEvent("Xóa tệp", target.name)
                                    send("250 File deleted")
                                } else {
                                    send("550 Could not delete file")
                                }
                            }

                            "MKD", "XMKD" -> {
                                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, arg)
                                if (target != null && !target.exists() && target.mkdirs()) {
                                    onFilesystemChanged(target.parentFile ?: rootDir)
                                    logEvent("Tạo thư mục", target.name)
                                    send("257 \"${WifiNetworkUtils.toVirtualPath(rootDir, target)}\" created")
                                } else {
                                    send("550 Could not create directory")
                                }
                            }

                            "RMD", "XRMD" -> {
                                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, arg)
                                if (target != null && target != rootDir.canonicalFile && target.exists() && target.isDirectory && target.deleteRecursively()) {
                                    onFilesystemChanged(target.parentFile ?: rootDir)
                                    logEvent("Xóa thư mục", target.name)
                                    send("250 Directory removed")
                                } else {
                                    send("550 Could not remove directory")
                                }
                            }

                            "RNFR" -> {
                                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, arg)
                                if (target != null && target.exists() && target != rootDir.canonicalFile) {
                                    pendingRenameFrom = target
                                    send("350 Ready for destination name")
                                } else {
                                    pendingRenameFrom = null
                                    send("550 Source not found")
                                }
                            }

                            "RNTO" -> {
                                val from = pendingRenameFrom
                                pendingRenameFrom = null
                                val to = WifiNetworkUtils.resolveConfinedPath(rootDir, currentVirtualDir, arg)
                                if (from != null && to != null && !to.exists() && from.renameTo(to)) {
                                    onFilesystemChanged(from.parentFile ?: rootDir)
                                    onFilesystemChanged(to.parentFile ?: rootDir)
                                    logEvent("Đổi tên", "${from.name} → ${to.name}")
                                    send("250 Rename successful")
                                } else {
                                    send("550 Rename failed")
                                }
                            }

                            else -> send("502 Command not implemented")
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Client disconnected
        } finally {
            closeDataChannel()
        }
    }

    private fun resolvePasvIp(client: Socket): String {
        val local = client.localAddress
        if (local != null && !local.isAnyLocalAddress) {
            val host = local.hostAddress
            if (!host.isNullOrBlank() && host.count { it == '.' } == 3) {
                return host
            }
        }
        return bindIpForPasv.takeIf { it.count { c -> c == '.' } == 3 } ?: InetAddress.getLoopbackAddress().hostAddress ?: "127.0.0.1"
    }

    private fun formatUnixListEntry(file: File, df: SimpleDateFormat): String {
        val isDir = file.isDirectory
        val perms = if (isDir) "drwxr-xr-x" else "-rw-r--r--"
        val size = if (isDir) 0L else file.length()
        val dateStr = df.format(Date(file.lastModified()))
        return "$perms 1 user group $size $dateStr ${file.name}"
    }

    private fun formatMlsdEntry(file: File, df: SimpleDateFormat): String {
        val isDir = file.isDirectory
        val type = if (isDir) "dir" else "file"
        val size = if (isDir) 0L else file.length()
        val modify = formatMdtm(file.lastModified(), df)
        return "type=$type;size=$size;modify=$modify; ${file.name}"
    }

    private fun formatMdtm(timeMillis: Long, df: SimpleDateFormat): String {
        return df.format(Date(timeMillis))
    }
}
