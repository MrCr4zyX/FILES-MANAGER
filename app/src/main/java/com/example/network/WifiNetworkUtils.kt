package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.MessageDigest
import java.security.SecureRandom

data class WifiNetworkStatus(
    val isWifiConnected: Boolean,
    val isAnyLanConnected: Boolean,
    val ipAddress: String?,
    val statusLabelVi: String
)

data class PcTransferHistoryEntry(
    val id: String,
    val timestampMillis: Long,
    val clientIp: String,
    val protocol: String,
    val action: String,
    val detail: String
)

data class ViewOnPcSettings(
    val closeOnExit: Boolean = true,
    val port: Int = 8304,
    val rootPath: String = "",
    val anonymousAllowed: Boolean = true,
    val username: String = "profiles",
    val passwordHash: String? = null,
    val charsetName: String = "UTF-8",
    val enableWebBrowserAccess: Boolean = true
) {
    val sanitizedPort: Int get() = port.coerceIn(1025, 65534)
    val webPort: Int get() = if (sanitizedPort < 65534) sanitizedPort + 1 else sanitizedPort - 1
    val accountDisplayLabel: String
        get() = if (anonymousAllowed || passwordHash.isNullOrBlank()) {
            "Ẩn danh (Anonymous)"
        } else {
            username.ifBlank { "profiles" }
        }
}

object WifiNetworkUtils {

    fun detectNetworkStatus(context: Context): WifiNetworkStatus {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val isEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val lanIp = findLocalIpv4Address()
        val hasLan = lanIp != null
        val label = when {
            isWifi && lanIp != null -> "Đã kết nối Wi-Fi"
            isEthernet && lanIp != null -> "Đã kết nối mạng LAN"
            lanIp != null -> "Đang kết nối mạng nội bộ / Hotspot"
            else -> "Chưa kết nối Wi-Fi"
        }
        return WifiNetworkStatus(
            isWifiConnected = isWifi,
            isAnyLanConnected = isWifi || isEthernet || hasLan,
            ipAddress = lanIp,
            statusLabelVi = label
        )
    }

    fun findLocalIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            var fallbackPrivate: String? = null
            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback || nif.isVirtual) continue
                val name = nif.name.lowercase()
                val isPreferred = name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("eth") || name.startsWith("swlan")
                for (addr in nif.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val host = addr.hostAddress ?: continue
                        if (isPreferred) return@runCatching host
                        if (fallbackPrivate == null && addr.isSiteLocalAddress) {
                            fallbackPrivate = host
                        }
                    }
                }
            }
            fallbackPrivate
        }.getOrNull()
    }

    /**
     * Verifies that [candidate] resolves strictly inside [rootDir] after canonicalization,
     * preventing path traversal (`..`) and symlink escapes.
     */
    fun resolveConfinedPath(rootDir: File, currentVirtualDir: String, requestedPath: String?): File? {
        return runCatching {
            val canonicalRoot = rootDir.canonicalFile
            val rootPath = canonicalRoot.path
            val normalizedReq = requestedPath?.trim()?.replace('\\', '/').orEmpty()
            if (normalizedReq.contains('\u0000')) return@runCatching null

            val combinedVirtual = when {
                normalizedReq.isEmpty() -> currentVirtualDir
                normalizedReq.startsWith("/") -> normalizedReq
                currentVirtualDir == "/" -> "/$normalizedReq"
                else -> "$currentVirtualDir/$normalizedReq"
            }

            val segments = ArrayDeque<String>()
            for (part in combinedVirtual.split('/')) {
                when (part) {
                    "", "." -> Unit
                    ".." -> if (segments.isNotEmpty()) segments.removeLast()
                    else -> segments.addLast(part)
                }
            }

            var current = canonicalRoot
            for (seg in segments) {
                current = File(current, seg)
            }
            val canonicalTarget = current.canonicalFile
            val targetPath = canonicalTarget.path
            val rootPrefix = if (rootPath.endsWith(File.separator)) rootPath else rootPath + File.separator
            if (targetPath == rootPath || targetPath.startsWith(rootPrefix)) {
                canonicalTarget
            } else {
                null
            }
        }.getOrNull()
    }

    fun toVirtualPath(rootDir: File, targetFile: File): String {
        val rootPath = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
        val targetPath = runCatching { targetFile.canonicalPath }.getOrDefault(targetFile.absolutePath)
        if (targetPath == rootPath) return "/"
        val prefix = if (rootPath.endsWith(File.separator)) rootPath else rootPath + File.separator
        val relative = if (targetPath.startsWith(prefix)) targetPath.removePrefix(prefix) else return "/"
        return "/" + relative.replace(File.separatorChar, '/')
    }

    fun hashPassword(password: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val digest = sha256(salt + password.toByteArray(Charsets.UTF_8))
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(digest, Base64.NO_WRAP)
        return "$saltB64:$hashB64"
    }

    fun verifyPassword(password: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank()) return false
        val parts = storedHash.split(':')
        if (parts.size != 2) return false
        return runCatching {
            val salt = Base64.decode(parts[0], Base64.DEFAULT)
            val expected = Base64.decode(parts[1], Base64.DEFAULT)
            val actual = sha256(salt + password.toByteArray(Charsets.UTF_8))
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)
    }

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)
}
