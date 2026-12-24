package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom

object VaultSecurityUtils {

    private val random = SecureRandom()

    fun isValidPinFormat(pin: String): Boolean =
        pin.length in 4..6 && pin.all { it.isDigit() }

    fun hashPin(pin: String): String {
        require(isValidPinFormat(pin)) { "Mã PIN phải gồm 4 đến 6 chữ số." }
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val digest = sha256(salt, pin)
        return "${salt.toHex()}:${digest.toHex()}"
    }

    fun verifyPin(pin: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank() || !pin.all { it.isDigit() } || pin.isEmpty()) return false
        val parts = storedHash.split(':')
        if (parts.size != 2) return false
        val salt = parts[0].hexToBytesOrNull() ?: return false
        val expected = parts[1].hexToBytesOrNull() ?: return false
        val actual = sha256(salt, pin)
        return MessageDigest.isEqual(actual, expected)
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
