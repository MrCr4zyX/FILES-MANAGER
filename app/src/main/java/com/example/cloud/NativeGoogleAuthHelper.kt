package com.example.cloud

import android.accounts.Account
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.AccountPicker
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Helper for native on-device Google account selection and OAuth 2.0 Drive scope
 * authorization via Google Play services (AccountPicker + Identity AuthorizationClient).
 *
 * Uses the app's registered Android OAuth 2.0 Client ID (package name + SHA-1)
 * in Google Cloud Console — no manual client secret or browser redirect required.
 */
object NativeGoogleAuthHelper {

    const val GOOGLE_ACCOUNT_TYPE = "com.google"

    private val DRIVE_SCOPES: List<Scope> = listOf(
        Scope(CloudProvider.GOOGLE_DRIVE.scope),
        Scope("email"),
        Scope("profile"),
        Scope("openid")
    )

    /**
     * Builds the system Google account picker intent so the user can pick any
     * Google account already signed in on the device (or add a new one).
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
     * Checks that the user actually kept the Google Drive scope enabled on the
     * granular OAuth consent screen before saving the session.
     */
    fun hasDriveScope(result: AuthorizationResult): Boolean {
        val required = CloudProvider.GOOGLE_DRIVE.scope
        return result.grantedScopes.any { granted ->
            granted == required || granted.equals(required, ignoreCase = true)
        }
    }

    /**
     * Returns true when an error from Google Play services indicates the Android OAuth
     * Client ID (package name + SHA-1) or Drive API is not yet configured in Cloud Console.
     */
    fun isConfigurationError(throwable: Throwable?): Boolean {
        val apiEx = throwable as? ApiException ?: return false
        return apiEx.statusCode == CommonStatusCodes.DEVELOPER_ERROR ||
            apiEx.statusCode == 10 ||
            apiEx.statusCode == 12500
    }

    fun formatAuthErrorMessage(throwable: Throwable?): String {
        val apiEx = throwable as? ApiException
        return when (apiEx?.statusCode) {
            CommonStatusCodes.DEVELOPER_ERROR, 10 ->
                "Google Cloud chưa nhận diện APK này (thiếu OAuth Client ID loại Android với Package Name + SHA-1)."
            12501, CommonStatusCodes.CANCELED ->
                "Bạn đã hủy cấp quyền Google Drive."
            CommonStatusCodes.NETWORK_ERROR ->
                "Lỗi kết nối mạng. Vui lòng kiểm tra Wi-Fi hoặc dữ liệu di động."
            CommonStatusCodes.SIGN_IN_REQUIRED ->
                "Phiên Google đã hết hạn. Vui lòng chọn lại tài khoản."
            else -> throwable?.message?.takeIf { it.isNotBlank() }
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
