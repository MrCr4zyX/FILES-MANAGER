package com.example.cloud

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class PendingOAuthRequest(
    val provider: CloudProvider,
    val state: String,
    val codeVerifier: String,
    val authorizationUrl: String
)

/**
 * Handles OAuth 2.0 Authorization Code + PKCE (S256) with CSRF state verification
 * and Android Keystore AES-256-GCM encrypted token persistence for Google Drive & OneDrive.
 */
class CloudOAuthManager(
    private val context: Context,
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getClientId(provider: CloudProvider): String {
        val raw = when (provider) {
            CloudProvider.GOOGLE_DRIVE -> BuildConfig.GOOGLE_DRIVE_CLIENT_ID
            CloudProvider.ONEDRIVE -> BuildConfig.ONEDRIVE_CLIENT_ID
        }.trim()
        return raw
    }

    fun isClientIdConfigured(provider: CloudProvider): Boolean {
        val id = getClientId(provider)
        if (id.isBlank() ||
            id.startsWith("YOUR_", ignoreCase = true) ||
            id.equals("null", ignoreCase = true) ||
            id.contains("://") ||
            id.contains('/')
        ) {
            return false
        }
        return when (provider) {
            CloudProvider.ONEDRIVE -> ONEDRIVE_UUID_REGEX.matches(id)
            CloudProvider.GOOGLE_DRIVE -> id.endsWith(".apps.googleusercontent.com", ignoreCase = true) || id.length >= 20
        }
    }

    fun beginAuthorization(provider: CloudProvider): Result<PendingOAuthRequest> = runCatching {
        val clientId = getClientId(provider)
        require(isClientIdConfigured(provider)) {
            "Chưa cấu hình Client ID cho ${provider.displayName} trong Secrets panel."
        }
        val verifier = generateCodeVerifier()
        val challenge = computeS256Challenge(verifier)
        val state = generateRandomToken(24)
        val url = buildAuthorizationUrl(
            provider = provider,
            clientId = clientId,
            codeChallenge = challenge,
            state = state
        )

        prefs.edit()
            .putString(KEY_PENDING_PROVIDER, provider.id)
            .putString(KEY_PENDING_STATE, state)
            .putString(KEY_PENDING_VERIFIER, verifier)
            .putLong(KEY_PENDING_CREATED_AT, System.currentTimeMillis())
            .apply()

        PendingOAuthRequest(
            provider = provider,
            state = state,
            codeVerifier = verifier,
            authorizationUrl = url
        )
    }

    suspend fun handleRedirectUri(uri: Uri): Result<Pair<CloudProvider, CloudTokenBundle>> = withContext(Dispatchers.IO) {
        runCatching {
            val expectedState = prefs.getString(KEY_PENDING_STATE, null)
            val verifier = prefs.getString(KEY_PENDING_VERIFIER, null)
            val pendingProviderId = prefs.getString(KEY_PENDING_PROVIDER, null)
            val createdAt = prefs.getLong(KEY_PENDING_CREATED_AT, 0L)
            val returnedState = uri.getQueryParameter("state")

            // Verify CSRF state first so a stray/spoofed intent cannot abort a legitimate login flow.
            if (expectedState.isNullOrBlank() || returnedState.isNullOrBlank() || !MessageDigest.isEqual(
                    expectedState.toByteArray(Charsets.UTF_8),
                    returnedState.toByteArray(Charsets.UTF_8)
                )
            ) {
                throw SecurityException("Mã xác nhận phiên OAuth không hợp lệ hoặc đã hết hạn.")
            }

            if (createdAt <= 0L || (System.currentTimeMillis() - createdAt) > PENDING_OAUTH_TTL_MILLIS) {
                clearPendingAuth()
                throw IllegalStateException("Phiên đăng nhập OAuth đã hết hạn. Vui lòng thử lại.")
            }

            val error = uri.getQueryParameter("error")
            if (!error.isNullOrBlank()) {
                val desc = uri.getQueryParameter("error_description") ?: error
                clearPendingAuth()
                throw IllegalStateException("Đăng nhập bị hủy hoặc lỗi: $desc")
            }

            val code = uri.getQueryParameter("code")
            if (code.isNullOrBlank()) {
                clearPendingAuth()
                throw IllegalArgumentException("Thiếu mã xác thực OAuth.")
            }

            val provider = CloudProvider.fromId(pendingProviderId)
                ?: CloudProvider.fromId(uri.pathSegments.firstOrNull())
                ?: throw IllegalArgumentException("Không xác định được nhà cung cấp Cloud Drive.")
            val codeVerifier = verifier ?: run {
                clearPendingAuth()
                throw IllegalStateException("Phiên PKCE đã hết hạn.")
            }

            clearPendingAuth()
            val bundle = exchangeAuthorizationCode(provider, code, codeVerifier).getOrThrow()
            provider to bundle
        }
    }

    fun cancelPendingAuthorization() {
        clearPendingAuth()
    }

    suspend fun exchangeAuthorizationCode(
        provider: CloudProvider,
        code: String,
        codeVerifier: String
    ): Result<CloudTokenBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val clientId = getClientId(provider)
            require(isClientIdConfigured(provider)) { "Thiếu Client ID cho ${provider.displayName}." }
            val endpoint = tokenEndpoint(provider)
            val form = FormBody.Builder()
                .add("client_id", clientId)
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", provider.redirectUri)
                .add("code_verifier", codeVerifier)
                .apply {
                    if (provider == CloudProvider.ONEDRIVE) {
                        add("scope", provider.scope)
                    }
                }
                .build()

            val request = Request.Builder()
                .url(endpoint)
                .post(form)
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = runCatching { JSONObject(bodyStr).optString("error_description") }
                        .getOrNull()?.takeIf { it.isNotBlank() }
                        ?: "HTTP ${response.code}"
                    throw IllegalStateException("Không thể đổi mã xác thực ${provider.displayName}: $msg")
                }
                parseTokenResponse(bodyStr, previousRefreshToken = null)
            }
        }
    }

    suspend fun refreshAccessToken(
        provider: CloudProvider,
        refreshToken: String
    ): Result<CloudTokenBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val clientId = getClientId(provider)
            require(isClientIdConfigured(provider)) { "Thiếu Client ID cho ${provider.displayName}." }
            val endpoint = tokenEndpoint(provider)
            val form = FormBody.Builder()
                .add("client_id", clientId)
                .add("grant_type", "refresh_token")
                .add("refresh_token", refreshToken)
                .apply {
                    if (provider == CloudProvider.ONEDRIVE) {
                        add("scope", provider.scope)
                    }
                }
                .build()

            val request = Request.Builder()
                .url(endpoint)
                .post(form)
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errorCode = runCatching { JSONObject(bodyStr).optString("error") }.getOrNull().orEmpty()
                    if (response.code == 401 || errorCode.equals("invalid_grant", ignoreCase = true)) {
                        throw CloudApiUnauthorizedException(
                            "Phiên đăng nhập ${provider.displayName} đã hết hạn. Vui lòng đăng nhập lại."
                        )
                    }
                    val detail = runCatching { JSONObject(bodyStr).optString("error_description") }
                        .getOrNull()?.takeIf { it.isNotBlank() }
                    throw IllegalStateException(
                        "Không thể làm mới phiên ${provider.displayName} (HTTP ${response.code})" +
                            (detail?.let { ": $it" } ?: ".")
                    )
                }
                parseTokenResponse(bodyStr, previousRefreshToken = refreshToken)
            }
        }
    }

    fun loadAccounts(): List<CloudAccount> {
        val raw = prefs.getString(KEY_ACCOUNTS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val provider = CloudProvider.fromId(obj.optString("provider")) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    add(
                        CloudAccount(
                            id = id,
                            provider = provider,
                            email = obj.optString("email"),
                            displayName = obj.optString("displayName").ifBlank { provider.displayName },
                            usedBytes = obj.optLong("usedBytes", 0L),
                            totalBytes = obj.optLong("totalBytes", 0L),
                            connectedAtMillis = obj.optLong("connectedAt", System.currentTimeMillis()),
                            isNativeGoogleAuth = obj.optBoolean("isNativeGoogleAuth", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveAccountAndTokens(account: CloudAccount, tokens: CloudTokenBundle) {
        val updated = loadAccounts().filterNot { it.id == account.id } + account
        val arr = JSONArray()
        updated.forEach { acc ->
            arr.put(
                JSONObject()
                    .put("id", acc.id)
                    .put("provider", acc.provider.id)
                    .put("email", acc.email)
                    .put("displayName", acc.displayName)
                    .put("usedBytes", acc.usedBytes)
                    .put("totalBytes", acc.totalBytes)
                    .put("connectedAt", acc.connectedAtMillis)
                    .put("isNativeGoogleAuth", acc.isNativeGoogleAuth)
            )
        }
        val tokenJson = JSONObject()
            .put("access", tokens.accessToken)
            .put("refresh", tokens.refreshToken ?: "")
            .put("expiresAt", tokens.expiresAtMillis)
            .toString()

        val encrypted = encryptString(tokenJson)
            ?: throw IllegalStateException("Không thể mã hóa an toàn phiên đăng nhập trên thiết bị này.")

        prefs.edit()
            .putString(KEY_ACCOUNTS_JSON, arr.toString())
            .putString(tokenPrefKey(account.id), encrypted)
            .apply()
    }

    fun loadTokens(accountId: String): CloudTokenBundle? {
        val encrypted = prefs.getString(tokenPrefKey(accountId), null) ?: return null
        val decrypted = decryptString(encrypted) ?: return null
        return runCatching {
            val obj = JSONObject(decrypted)
            val access = obj.optString("access").takeIf { it.isNotBlank() } ?: return@runCatching null
            val refresh = obj.optString("refresh").takeIf { it.isNotBlank() }
            val expiresAt = obj.optLong("expiresAt", 0L)
            CloudTokenBundle(accessToken = access, refreshToken = refresh, expiresAtMillis = expiresAt)
        }.getOrNull()
    }

    fun removeAccount(accountId: String) {
        val remaining = loadAccounts().filterNot { it.id == accountId }
        val arr = JSONArray()
        remaining.forEach { acc ->
            arr.put(
                JSONObject()
                    .put("id", acc.id)
                    .put("provider", acc.provider.id)
                    .put("email", acc.email)
                    .put("displayName", acc.displayName)
                    .put("usedBytes", acc.usedBytes)
                    .put("totalBytes", acc.totalBytes)
                    .put("connectedAt", acc.connectedAtMillis)
                    .put("isNativeGoogleAuth", acc.isNativeGoogleAuth)
            )
        }
        prefs.edit()
            .putString(KEY_ACCOUNTS_JSON, arr.toString())
            .remove(tokenPrefKey(accountId))
            .apply()
    }

    private fun clearPendingAuth() {
        prefs.edit()
            .remove(KEY_PENDING_PROVIDER)
            .remove(KEY_PENDING_STATE)
            .remove(KEY_PENDING_VERIFIER)
            .remove(KEY_PENDING_CREATED_AT)
            .apply()
    }

    private fun tokenPrefKey(accountId: String): String = "enc_tok_$accountId"

    private fun tokenEndpoint(provider: CloudProvider): String = when (provider) {
        CloudProvider.GOOGLE_DRIVE -> "https://oauth2.googleapis.com/token"
        CloudProvider.ONEDRIVE -> "https://login.microsoftonline.com/common/oauth2/v2.0/token"
    }

    private fun getOrCreateKeystoreKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return@runCatching existing
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        kg.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        kg.generateKey()
    }.getOrNull()

    private fun encryptString(plainText: String): String? {
        val key = getOrCreateKeystoreKey() ?: return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            "ks1:$ivB64:$dataB64"
        }.getOrNull()
    }

    private fun decryptString(payload: String): String? {
        if (!payload.startsWith("ks1:")) return null
        return runCatching {
            val parts = payload.split(':')
            if (parts.size != 3) return@runCatching null
            val key = getOrCreateKeystoreKey() ?: return@runCatching null
            val iv = Base64.decode(parts[1], Base64.DEFAULT)
            val data = Base64.decode(parts[2], Base64.DEFAULT)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "pro_files_cloud_oauth_store"
        private const val KEY_ACCOUNTS_JSON = "cloud_accounts_json"
        private const val KEY_PENDING_PROVIDER = "pending_oauth_provider"
        private const val KEY_PENDING_STATE = "pending_oauth_state"
        private const val KEY_PENDING_VERIFIER = "pending_oauth_verifier"
        private const val KEY_PENDING_CREATED_AT = "pending_oauth_created_at"
        private const val PENDING_OAUTH_TTL_MILLIS = 10L * 60L * 1000L
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "pro_files_cloud_token_aes_key"
        private val ONEDRIVE_UUID_REGEX = Regex(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
        )

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        fun generateCodeVerifier(): String = generateRandomToken(48)

        fun generateRandomToken(numBytes: Int): String {
            val bytes = ByteArray(numBytes)
            SecureRandom().nextBytes(bytes)
            return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }

        fun computeS256Challenge(codeVerifier: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(codeVerifier.toByteArray(Charsets.US_ASCII))
            return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }

        fun buildAuthorizationUrl(
            provider: CloudProvider,
            clientId: String,
            codeChallenge: String,
            state: String
        ): String {
            val base = when (provider) {
                CloudProvider.GOOGLE_DRIVE -> "https://accounts.google.com/o/oauth2/v2/auth"
                CloudProvider.ONEDRIVE -> "https://login.microsoftonline.com/common/oauth2/v2.0/authorize"
            }
            val builder = Uri.parse(base).buildUpon()
                .appendQueryParameter("client_id", clientId)
                .appendQueryParameter("redirect_uri", provider.redirectUri)
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("scope", provider.scope)
                .appendQueryParameter("code_challenge", codeChallenge)
                .appendQueryParameter("code_challenge_method", "S256")
                .appendQueryParameter("state", state)
            if (provider == CloudProvider.GOOGLE_DRIVE) {
                builder.appendQueryParameter("access_type", "offline")
                builder.appendQueryParameter("prompt", "consent select_account")
            } else {
                builder.appendQueryParameter("response_mode", "query")
                builder.appendQueryParameter("prompt", "select_account")
            }
            return builder.build().toString()
        }

        fun parseTokenResponse(
            jsonBody: String,
            previousRefreshToken: String?,
            nowMillis: Long = System.currentTimeMillis()
        ): CloudTokenBundle {
            val obj = JSONObject(jsonBody)
            val accessToken = obj.optString("access_token")
            require(accessToken.isNotBlank()) { "Phản hồi OAuth không chứa access_token." }
            val refreshToken = obj.optString("refresh_token").takeIf { it.isNotBlank() } ?: previousRefreshToken
            val expiresInSeconds = obj.optLong("expires_in", 3600L).coerceAtLeast(60L)
            return CloudTokenBundle(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtMillis = nowMillis + expiresInSeconds * 1000L
            )
        }
    }
}
