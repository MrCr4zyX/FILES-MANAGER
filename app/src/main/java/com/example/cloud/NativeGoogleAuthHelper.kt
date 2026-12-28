package com.example.cloud

import android.accounts.Account
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.AccountPicker
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Helper for native on-device Google sign-in and OAuth 2.0 Drive scope authorization.
 *
 * Uses Credential Manager (`GetSignInWithGoogleOption`) when a valid Web OAuth 2.0 Client ID
 * is configured so users get the modern Google Play services account chooser + consent dialog
 * with avatars, names, and emails. Falls back cleanly to `AccountPicker` + `AuthorizationClient`
 * on older devices or when a Web Client ID is not yet set in Secrets.
 */
object NativeGoogleAuthHelper {

    const val GOOGLE_ACCOUNT_TYPE = "com.google"

    private val DRIVE_SCOPES: List<Scope> = listOf(
        Scope(CloudProvider.GOOGLE_DRIVE.scope)
    )

    /**
     * Validates that the configured Google Client ID is a real Web OAuth 2.0 Client ID
     * (not a blank value, placeholder, or redirect URI pasted by mistake).
     */
    fun isValidGoogleWebClientId(clientId: String): Boolean {
        val trimmed = clientId.trim()
        return trimmed.length >= 30 &&
            !trimmed.contains("://") &&
            !trimmed.contains("/") &&
            !trimmed.contains(" ") &&
            trimmed.endsWith(".apps.googleusercontent.com", ignoreCase = true)
    }

    /**
     * Shows the modern Google Play services "Choose an account to continue to PRO Files"
     * bottom/modal dialog via Credential Manager (`GetSignInWithGoogleOption`).
     */
    suspend fun signInWithGoogleCredentialManager(
        context: Context,
        serverClientId: String
    ): Result<GoogleIdTokenCredential> = runCatching {
        val activityContext = findActivityContext(context) ?: context
        val nonceBytes = ByteArray(24)
        SecureRandom().nextBytes(nonceBytes)
        val nonce = Base64.encodeToString(nonceBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        val googleOption = GetSignInWithGoogleOption.Builder(serverClientId.trim())
            .setNonce(nonce)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        val credentialManager = CredentialManager.create(activityContext)
        val response = credentialManager.getCredential(
            context = activityContext,
            request = request
        )
        val credential = response.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            GoogleIdTokenCredential.createFrom(credential.data)
        } else {
            throw IllegalStateException("Không nhận được thông tin tài khoản Google hợp lệ.")
        }
    }

    /**
     * Clears cached Credential Manager state on disconnect so the user can choose a different
     * Google account next time.
     */
    suspend fun clearCredentialState(context: Context) {
        runCatching {
            CredentialManager.create(context.applicationContext)
                .clearCredentialState(ClearCredentialStateRequest())
        }
    }

    private fun findActivityContext(context: Context): Context? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is android.app.Activity) return current
            current = current.baseContext
        }
        return null
    }

    /**
     * Builds the system Google account picker intent as a fallback when Credential Manager
     * is unavailable or a Web OAuth Client ID has not been configured yet.
     */
    fun createChooseAccountIntent(): Intent {
        val options = AccountPicker.AccountChooserOptions.Builder()
            .setAllowableAccountsTypes(listOf(GOOGLE_ACCOUNT_TYPE))
            .setAlwaysShowAccountPicker(true)
            .build()
        return AccountPicker.newChooseAccountIntent(options)
    }

    /**
     * Requests an access token for the chosen Google account using AuthorizationClient.
     * If user consent is required, returns an [AuthorizationResult] with `hasResolution() == true`
     * and a `pendingIntent` to launch the native Google consent sheet.
     */
    suspend fun authorizeDriveAccess(
        context: Context,
        accountEmail: String
    ): Result<AuthorizationResult> = runCatching {
        val account = Account(accountEmail, GOOGLE_ACCOUNT_TYPE)
        val request = AuthorizationRequest.builder()
            .setAccount(account)
            .setRequestedScopes(DRIVE_SCOPES)
            .build()

        suspendCancellableCoroutine { cont ->
            Identity.getAuthorizationClient(context)
                .authorize(request)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resumeWithException(e)
                }
        }
    }

    suspend fun clearCachedToken(context: Context, accessToken: String) {
        if (accessToken.isBlank()) return
        runCatching {
            suspendCancellableCoroutine<Unit> { cont ->
                Identity.getAuthorizationClient(context)
                    .clearToken(ClearTokenRequest.builder().setToken(accessToken).build())
                    .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(Unit) }
            }
        }
    }

    /**
     * Checks that the user kept the Google Drive scope enabled on the consent screen.
     * Note: Some Play services / OEM builds return an empty `grantedScopes` list alongside
     * a valid token; in that case let the subsequent Drive API `/about` call verify permissions.
     */
    fun hasDriveScope(result: AuthorizationResult): Boolean {
        val scopes = result.grantedScopes
        if (scopes.isEmpty()) return true
        val required = CloudProvider.GOOGLE_DRIVE.scope
        return scopes.any { granted ->
            granted.equals(required, ignoreCase = true) ||
                granted.contains("/auth/drive", ignoreCase = true)
        }
    }

    /**
     * Returns true when an error from Google Play services indicates the Android OAuth
     * Client ID (package name + SHA-1) or Drive API is not yet configured in Cloud Console.
     */
    fun isConfigurationError(throwable: Throwable?): Boolean {
        val msg = throwable?.message.orEmpty()
        if (msg.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true) ||
            msg.contains("API_NOT_CONNECTED", ignoreCase = true)
        ) {
            return true
        }
        val apiEx = throwable as? ApiException ?: return false
        return apiEx.statusCode == CommonStatusCodes.DEVELOPER_ERROR ||
            apiEx.statusCode == 10 ||
            apiEx.statusCode == 12500 ||
            apiEx.statusCode == 28444 ||
            (apiEx.statusCode == CommonStatusCodes.INTERNAL_ERROR && msg.contains("CONSOLE", ignoreCase = true))
    }

    fun isUserCancellation(throwable: Throwable?): Boolean {
        if (throwable is GetCredentialCancellationException) return true
        val apiEx = throwable as? ApiException ?: return false
        return apiEx.statusCode == 12501 || apiEx.statusCode == CommonStatusCodes.CANCELED
    }

    fun shouldFallbackFromCredentialManager(throwable: Throwable?): Boolean {
        if (throwable == null || isUserCancellation(throwable)) return false
        return throwable is NoCredentialException || throwable is GetCredentialException
    }

    fun formatAuthErrorMessage(throwable: Throwable?): String {
        if (throwable is GetCredentialCancellationException) {
            return "Bạn đã hủy đăng nhập Google."
        }
        val msg = throwable?.message.orEmpty()
        if (msg.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true)) {
            return "APK này chưa khớp OAuth Client ID loại Android trên Google Cloud (Package Name + SHA-1 chưa đăng ký). Hãy mở hướng dẫn để sao chép SHA-1."
        }
        val apiEx = throwable as? ApiException
        return when (apiEx?.statusCode) {
            CommonStatusCodes.DEVELOPER_ERROR, 10, 28444 ->
                "Google Cloud chưa nhận diện APK này (thiếu OAuth Client ID loại Android với Package Name + SHA-1)."
            12500 ->
                "Đăng nhập Google thất bại (mã 12500). Vui lòng kiểm tra SHA-1, Package Name và màn hình đồng ý OAuth trên Google Cloud Console."
            12501, CommonStatusCodes.CANCELED ->
                "Bạn đã hủy cấp quyền Google Drive."
            CommonStatusCodes.NETWORK_ERROR ->
                "Lỗi kết nối mạng. Vui lòng kiểm tra Wi-Fi hoặc dữ liệu di động."
            CommonStatusCodes.SIGN_IN_REQUIRED ->
                "Phiên Google đã hết hạn. Vui lòng chọn lại tài khoản."
            else -> msg.takeIf { it.isNotBlank() }
                ?: "Không thể ủy quyền Google Drive trên thiết bị này."
        }
    }

    /**
     * Reads the current APK signing certificate SHA-1 fingerprint at runtime so the
     * setup guide always displays the exact fingerprint for either debug or release builds.
     */
    @Suppress("DEPRECATION")
    fun getCurrentAppSha1(context: Context): String? = runCatching {
        val pm = context.packageManager
        val pkgName = context.packageName
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo ?: return@runCatching null
            val sig = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners.firstOrNull()
            } else {
                signingInfo.signingCertificateHistory.firstOrNull()
            }
            sig?.toByteArray()
        } else {
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return@runCatching null

        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.joinToString(":") { b -> "%02X".format(b) }
    }.getOrNull()
}
