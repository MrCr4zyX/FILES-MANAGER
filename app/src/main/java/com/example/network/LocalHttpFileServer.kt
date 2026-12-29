package com.example.network

import android.util.Base64
import com.example.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Companion local LAN HTTP file browser server so users can also open phone files directly
 * in Chrome / Edge / Safari on PC without installing any FTP client.
 */
class LocalHttpFileServer(
    private val settings: ViewOnPcSettings,
    private val rootDir: File,
    private val onEvent: (PcTransferHistoryEntry) -> Unit,
    private val onFilesystemChanged: (File) -> Unit = {}
) {
    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null
    private val activeSockets = CopyOnWriteArrayList<Socket>()

    @Volatile
    var boundPort: Int = settings.webPort
        private set

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false

    fun start(): Result<Int> = runCatching {
        require(rootDir.exists() && rootDir.isDirectory) {
            "Thư mục gốc không tồn tại."
        }
        val socket = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(settings.webPort))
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
                activeSockets.add(client)
                launch {
                    try {
                        handleHttpClient(client)
                    } finally {
                        activeSockets.remove(client)
                        runCatching { client.close() }
                    }
                }
            }
        }
        boundPort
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

    private fun handleHttpClient(socket: Socket) {
        socket.soTimeout = 30_000
        val clientIp = socket.inetAddress?.hostAddress ?: "unknown"
        val input = BufferedInputStream(socket.getInputStream(), 64 * 1024)
        val output = BufferedOutputStream(socket.getOutputStream(), 64 * 1024)

        val requestLine = readAsciiLine(input) ?: return
        val parts = requestLine.split(' ')
        if (parts.size < 2) return
        val method = parts[0].uppercase(Locale.ROOT)
        val rawTarget = parts[1]

        val headers = LinkedHashMap<String, String>()
        while (true) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase(Locale.ROOT)] =
                    line.substring(idx + 1).trim()
            }
        }

        // Enforce HTTP Basic Auth when account protection is enabled
        val requireAuth = !settings.anonymousAllowed && !settings.passwordHash.isNullOrBlank()
        if (requireAuth && !isAuthorized(headers["authorization"])) {
            sendResponse(
                output = output,
                status = "401 Unauthorized",
                contentType = "text/plain; charset=utf-8",
                body = "Yêu cầu đăng nhập tài khoản PRO Files.".toByteArray(Charsets.UTF_8),
                extraHeaders = mapOf("WWW-Authenticate" to "Basic realm=\"PRO Files\"")
            )
            return
        }

        val queryIdx = rawTarget.indexOf('?')
        val route = if (queryIdx >= 0) rawTarget.substring(0, queryIdx) else rawTarget
        val queryMap = parseQuery(if (queryIdx >= 0) rawTarget.substring(queryIdx + 1) else "")

        when {
            method == "GET" && (route == "/" || route == "/browse") -> {
                val requestedDir = queryMap["path"] ?: "/"
                val dir = WifiNetworkUtils.resolveConfinedPath(rootDir, "/", requestedDir)
                if (dir == null || !dir.exists() || !dir.isDirectory) {
                    sendResponse(output, "403 Forbidden", "text/plain; charset=utf-8", "Không có quyền truy cập.".toByteArray())
                    return
                }
                val html = renderDirectoryHtml(dir)
                sendResponse(output, "200 OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
            }

            method == "GET" && route == "/download" -> {
                val requestedPath = queryMap["path"] ?: ""
                val file = WifiNetworkUtils.resolveConfinedPath(rootDir, "/", requestedPath)
                if (file == null || !file.exists() || !file.isFile || !file.canRead()) {
                    sendResponse(output, "404 Not Found", "text/plain; charset=utf-8", "Không tìm thấy tệp.".toByteArray())
                    return
                }
                val safeName = file.name.replace("\"", "").replace("\r", "").replace("\n", "")
                val encodedName = URLEncoder.encode(safeName, "UTF-8").replace("+", "%20")
                val headerText = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: application/octet-stream\r\n")
                    append("Content-Length: ${file.length()}\r\n")
                    append("Content-Disposition: attachment; filename=\"$safeName\"; filename*=UTF-8''$encodedName\r\n")
                    append("X-Content-Type-Options: nosniff\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(headerText.toByteArray(Charsets.UTF_8))
                BufferedInputStream(file.inputStream(), 64 * 1024).use { fin ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = fin.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                    }
                }
                output.flush()
                logEvent(clientIp, "Tải xuống Web", file.name)
            }

            method == "POST" && route == "/upload" -> {
                val dirPath = queryMap["dir"] ?: "/"
                val rawName = queryMap["name"]?.trim().orEmpty()
                val safeFileName = File(rawName).name.trim()
                val contentLength = headers["content-length"]?.toLongOrNull() ?: -1L
                val dir = WifiNetworkUtils.resolveConfinedPath(rootDir, "/", dirPath)
                if (dir == null || !dir.isDirectory || safeFileName.isEmpty() || safeFileName == "." || safeFileName == ".." || contentLength < 0L) {
                    sendResponse(output, "400 Bad Request", "text/plain; charset=utf-8", "Yêu cầu tải lên không hợp lệ.".toByteArray())
                    return
                }
                val target = WifiNetworkUtils.resolveConfinedPath(rootDir, WifiNetworkUtils.toVirtualPath(rootDir, dir), safeFileName)
                if (target == null || target.isDirectory) {
                    sendResponse(output, "403 Forbidden", "text/plain; charset=utf-8", "Đường dẫn không hợp lệ.".toByteArray())
                    return
                }
                val tempFile = File(dir, ".upload_tmp_${java.util.UUID.randomUUID()}")
                var remaining = contentLength
                val uploadCompleted = try {
                    BufferedOutputStream(FileOutputStream(tempFile), 64 * 1024).use { fout ->
                        val buf = ByteArray(64 * 1024)
                        while (remaining > 0L) {
                            val toRead = minOf(buf.size.toLong(), remaining).toInt()
                            val read = input.read(buf, 0, toRead)
                            if (read <= 0) break
                            fout.write(buf, 0, read)
                            remaining -= read
                        }
                        fout.flush()
                    }
                    remaining == 0L
                } catch (_: Throwable) {
                    false
                }
                if (!uploadCompleted) {
                    runCatching { tempFile.delete() }
                    sendResponse(output, "400 Bad Request", "text/plain; charset=utf-8", "Tải lên bị gián đoạn.".toByteArray())
                    return
                }
                var backupFile: File? = null
                if (target.exists()) {
                    val backup = File(dir, ".upload_bak_${java.util.UUID.randomUUID()}")
                    if (target.renameTo(backup)) {
                        backupFile = backup
                    }
                }
                if (!tempFile.renameTo(target)) {
                    backupFile?.let { if (!target.exists()) it.renameTo(target) }
                    runCatching { tempFile.delete() }
                    sendResponse(output, "500 Internal Server Error", "text/plain; charset=utf-8", "Không thể lưu tệp.".toByteArray())
                    return
                }
                backupFile?.let { runCatching { it.delete() } }
                onFilesystemChanged(target.parentFile ?: rootDir)
                logEvent(clientIp, "Tải lên từ Web", target.name)
                sendResponse(output, "200 OK", "text/plain; charset=utf-8", "OK".toByteArray())
            }

            else -> {
                sendResponse(output, "404 Not Found", "text/plain; charset=utf-8", "Not found".toByteArray())
            }
        }
    }

    private fun isAuthorized(authHeader: String?): Boolean {
        if (authHeader.isNullOrBlank() || !authHeader.startsWith("Basic ", ignoreCase = true)) return false
        return runCatching {
            val decoded = String(Base64.decode(authHeader.substring(6).trim(), Base64.DEFAULT), Charsets.UTF_8)
            val colon = decoded.indexOf(':')
            if (colon < 0) return@runCatching false
            val user = decoded.substring(0, colon)
            val pass = decoded.substring(colon + 1)
            val expectedUser = settings.username.ifBlank { "profiles" }
            user == expectedUser && WifiNetworkUtils.verifyPassword(pass, settings.passwordHash)
        }.getOrDefault(false)
    }

    private fun renderDirectoryHtml(dir: File): String {
        val virtualPath = WifiNetworkUtils.toVirtualPath(rootDir, dir)
        val escapedPath = escapeHtml(virtualPath)
        val encodedDir = urlEncode(virtualPath)
        val parentRow = if (virtualPath != "/") {
            val parent = dir.parentFile?.let { WifiNetworkUtils.toVirtualPath(rootDir, it) } ?: "/"
            """<tr><td>📁 <a href="/browse?path=${urlEncode(parent)}">.. (Thư mục cha)</a></td><td>—</td><td>—</td></tr>"""
        } else {
            ""
        }

        val entries = dir.listFiles()
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
            .orEmpty()

        val rows = buildString {
            append(parentRow)
            for (file in entries) {
                val childVirtual = WifiNetworkUtils.toVirtualPath(rootDir, file)
                val safeName = escapeHtml(file.name)
                val encodedChild = urlEncode(childVirtual)
                if (file.isDirectory) {
                    append("""<tr><td>📁 <a href="/browse?path=$encodedChild">$safeName</a></td><td>Thư mục</td><td>—</td></tr>""")
                } else {
                    val sizeLabel = escapeHtml(Formatters.formatFileSize(file.length()))
                    append("""<tr><td>📄 $safeName</td><td>$sizeLabel</td><td><a class="btn" href="/download?path=$encodedChild">Tải xuống</a></td></tr>""")
                }
            }
        }

        return """
            <!doctype html>
            <html lang="vi">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1" />
              <title>PRO Files — $escapedPath</title>
              <style>
                body { font-family: system-ui, -apple-system, sans-serif; margin: 0; background: #0f172a; color: #e2e8f0; }
                header { background: #1e293b; padding: 16px 24px; border-bottom: 1px solid #334155; display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; }
                h1 { font-size: 18px; margin: 0; color: #38bdf8; }
                .path { font-family: monospace; font-size: 13px; color: #94a3b8; }
                main { max-width: 960px; margin: 20px auto; padding: 0 16px; }
                table { width: 100%; border-collapse: collapse; background: #1e293b; border-radius: 12px; overflow: hidden; }
                th, td { text-align: left; padding: 12px 14px; border-bottom: 1px solid #334155; font-size: 14px; }
                th { background: #0f172a; color: #94a3b8; font-weight: 600; }
                a { color: #38bdf8; text-decoration: none; }
                a:hover { text-decoration: underline; }
                .btn { background: #0284c7; color: #fff; padding: 6px 12px; border-radius: 8px; font-size: 13px; display: inline-block; }
                .upload-bar { display: flex; gap: 8px; align-items: center; }
                button { background: #22c55e; color: #052e16; border: none; padding: 8px 14px; border-radius: 8px; font-weight: 600; cursor: pointer; }
              </style>
            </head>
            <body>
              <header>
                <div>
                  <h1>PRO Files — Truy cập từ PC</h1>
                  <div class="path">$escapedPath</div>
                </div>
                <div class="upload-bar">
                  <input type="file" id="fileInput" />
                  <button type="button" onclick="uploadSelected()">Tải tệp lên điện thoại</button>
                </div>
              </header>
              <main>
                <table>
                  <thead><tr><th>Tên</th><th>Kích thước</th><th>Thao tác</th></tr></thead>
                  <tbody>$rows</tbody>
                </table>
              </main>
              <script>
                async function uploadSelected() {
                  const input = document.getElementById('fileInput');
                  if (!input.files || !input.files.length) return;
                  const f = input.files[0];
                  const res = await fetch('/upload?dir=$encodedDir&name=' + encodeURIComponent(f.name), {
                    method: 'POST',
                    body: f
                  });
                  if (res.ok) location.reload();
                  else alert('Tải lên thất bại.');
                }
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    private fun sendResponse(
        output: BufferedOutputStream,
        status: String,
        contentType: String,
        body: ByteArray,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val header = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            extraHeaders.forEach { (k, v) -> append("$k: $v\r\n") }
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(Charsets.UTF_8))
        output.write(body)
        output.flush()
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString(Charsets.UTF_8.name())
            }
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
            if (baos.size() > 8192) break
        }
        return baos.toString(Charsets.UTF_8.name())
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val key = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault(pair.substring(0, eq))
                val value = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault(pair.substring(eq + 1))
                map[key] = value
            }
        }
        return map
    }

    private fun logEvent(clientIp: String, action: String, detail: String) {
        onEvent(
            PcTransferHistoryEntry(
                id = UUID.randomUUID().toString(),
                timestampMillis = System.currentTimeMillis(),
                clientIp = clientIp,
                protocol = "Web",
                action = action,
                detail = detail
            )
        )
    }

    companion object {
        fun escapeHtml(raw: String): String = buildString(raw.length + 16) {
            for (ch in raw) {
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&#39;")
                    else -> append(ch)
                }
            }
        }

        private fun urlEncode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
