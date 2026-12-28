package com.example.cloud

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.Collections
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight loopback-only (`127.0.0.1`) HTTP Range proxy for progressive streaming of
 * authenticated Google Drive videos and audio in Android [android.widget.VideoView] / [android.media.MediaPlayer].
 *
 * Forwards exact `Range` headers with `Authorization: Bearer <token>` via OkHttp so large files
 * start playing as soon as the first chunks arrive and support fast seeking without downloading
 * the entire file to device storage.
 */
class CloudVideoStreamProxy(
    private val targetUrl: String,
    private val accessToken: String,
    private val fallbackContentType: String = "video/mp4"
) {
    private val running = AtomicBoolean(false)
    private val activeCalls = Collections.synchronizedSet(mutableSetOf<Call>())
    private val executor = Executors.newCachedThreadPool()
    private val sessionToken: String = generateSessionToken()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Volatile
    private var serverSocket: ServerSocket? = null

    fun start(): String {
        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        serverSocket = server
        running.set(true)
        executor.execute {
            while (running.get() && !server.isClosed) {
                val clientSocket = runCatching { server.accept() }.getOrNull() ?: break
                executor.execute { handleClient(clientSocket) }
            }
        }
        return "http://127.0.0.1:${server.localPort}/stream/$sessionToken"
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        synchronized(activeCalls) {
            activeCalls.forEach { runCatching { it.cancel() } }
            activeCalls.clear()
        }
        runCatching { serverSocket?.close() }
        serverSocket = null
        executor.shutdownNow()
    }

    private fun handleClient(socket: Socket) {
        var call: Call? = null
        try {
            socket.use { s ->
                s.tcpNoDelay = true
                s.soTimeout = 30_000
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.US_ASCII))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.ROOT)
                val path = parts[1]

                // Reject any request that does not carry our random one-time session token
                if (!path.startsWith("/stream/$sessionToken")) {
                    writeSimpleResponse(s, 403, "Forbidden")
                    return
                }

                var rangeHeader: String? = null
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val name = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                        if (name == "range") {
                            rangeHeader = line.substring(colon + 1).trim()
                        }
                    }
                }

                val isHead = method == "HEAD"
                val reqBuilder = Request.Builder()
                    .url(targetUrl)
                    .header("Authorization", "Bearer $accessToken")
                    .header("Accept-Encoding", "identity")
                if (!rangeHeader.isNullOrBlank()) {
                    reqBuilder.header("Range", rangeHeader)
                }
                if (isHead) {
                    reqBuilder.head()
                } else {
                    reqBuilder.get()
                }

                call = client.newCall(reqBuilder.build())
                activeCalls.add(call)
                call.execute().use { upstream ->
                    val statusCode = upstream.code
                    val statusText = when (statusCode) {
                        200 -> "OK"
                        206 -> "Partial Content"
                        416 -> "Range Not Satisfiable"
                        else -> upstream.message.ifBlank { "Error" }
                    }
                    val contentType = upstream.header("Content-Type")
                        ?.takeIf { it.isNotBlank() }
                        ?: fallbackContentType
                    val contentLength = upstream.header("Content-Length")
                    val contentRange = upstream.header("Content-Range")

                    val out = BufferedOutputStream(s.getOutputStream(), 64 * 1024)
                    val headerSb = StringBuilder()
                    headerSb.append("HTTP/1.1 ").append(statusCode).append(' ').append(statusText).append("\r\n")
                    headerSb.append("Content-Type: ").append(contentType).append("\r\n")
                    headerSb.append("Accept-Ranges: bytes\r\n")
                    if (!contentLength.isNullOrBlank()) {
                        headerSb.append("Content-Length: ").append(contentLength).append("\r\n")
                    }
                    if (!contentRange.isNullOrBlank()) {
                        headerSb.append("Content-Range: ").append(contentRange).append("\r\n")
                    }
                    headerSb.append("Connection: close\r\n\r\n")
                    out.write(headerSb.toString().toByteArray(Charsets.US_ASCII))
                    out.flush()

                    if (!isHead && upstream.isSuccessful) {
                        val body = upstream.body ?: return
                        body.byteStream().use { input ->
                            val buf = ByteArray(64 * 1024)
                            while (running.get()) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                out.flush()
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // Client disconnected (seek or swipe away) — normal during progressive streaming
        } finally {
            if (call != null) activeCalls.remove(call)
        }
    }

    private fun writeSimpleResponse(socket: Socket, code: Int, message: String) {
        val resp = "HTTP/1.1 $code $message\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        socket.getOutputStream().write(resp.toByteArray(Charsets.US_ASCII))
        socket.getOutputStream().flush()
    }

    private fun generateSessionToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
