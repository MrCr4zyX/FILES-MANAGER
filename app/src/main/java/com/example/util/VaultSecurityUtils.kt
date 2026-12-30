package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom

object VaultSecurityUtils {

    private val random = SecureRandom()

    fun isValidPinFormat(pin: String): Boolean =
        pin.length in 4..6 && pin.all { it in '0'..'9' }

    fun hashPin(pin: String): String {
        require(isValidPinFormat(pin)) { "Mã PIN phải gồm 4 đến 6 chữ số." }
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val digest = derive(salt, pin)
        return "v2:${salt.toHex()}:${digest.toHex()}"
    }

    fun verifyPin(pin: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank() || !pin.all { it.isDigit() } || pin.isEmpty()) return false
        val parts = storedHash.split(':')
        val modern = parts.size == 3 && parts[0] == "v2"
        if (!modern && parts.size != 2) return false
        val salt = parts[if (modern) 1 else 0].hexToBytesOrNull() ?: return false
        val expected = parts[if (modern) 2 else 1].hexToBytesOrNull() ?: return false
        if (salt.size != 16 || expected.size != 32) return false
        val actual = if (modern) derive(salt, pin) else sha256(salt, pin)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun derive(salt: ByteArray, pin: String): ByteArray {
        val algorithm = "PBKDF2WithHmacSHA1"
        val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 210_000, 256)
        return try { javax.crypto.SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    private fun sha256(salt: ByteArray, pin: String): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(pin.toByteArray(Charsets.UTF_8))
        return md.digest()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytesOrNull(): ByteArray? {
        if (length % 2 != 0) return null
        return runCatching {
            ByteArray(length / 2) { idx ->
                substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}
