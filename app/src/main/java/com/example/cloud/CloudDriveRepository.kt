package com.example.cloud

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

/**
 * Unified repository managing Google Drive & Microsoft OneDrive OAuth sessions and file operations.
 */
class CloudDriveRepository(context: Context) {

    private val appContext = context.applicationContext
    private val httpClient = CloudOAuthManager.defaultOkHttpClient()
    val oauthManager = CloudOAuthManager(appContext, httpClient)
    private val googleDriveClient = GoogleDriveClient(httpClient)
    private val oneDriveClient = OneDriveClient(httpClient)

    private val _accounts = MutableStateFlow(oauthManager.loadAccounts())
    val accounts: StateFlow<List<CloudAccount>> = _accounts.asStateFlow()

    fun isProviderConfigured(provider: CloudProvider): Boolean =
        provider == CloudProvider.GOOGLE_DRIVE || oauthManager.isClientIdConfigured(provider)

    fun startOAuth(provider: CloudProvider): Result<PendingOAuthRequest> =
        oauthManager.beginAuthorization(provider)

    suspend fun completeNativeGoogleDriveSignIn(
        selectedEmail: String,
        accessToken: String
    ): Result<CloudAccount> = runCatching {
        val fetched = googleDriveClient.fetchAccountProfile(accessToken).getOrNull()
        val effectiveEmail = fetched?.email?.takeIf { it.isNotBlank() } ?: selectedEmail
        val account = CloudAccount(
            id = "google_${effectiveEmail.lowercase(Locale.ROOT).ifBlank { "account" }}",
            provider = CloudProvider.GOOGLE_DRIVE,
            email = effectiveEmail,
            displayName = fetched?.displayName?.ifBlank { effectiveEmail } ?: effectiveEmail,
            usedBytes = fetched?.usedBytes ?: 0L,
            totalBytes = fetched?.totalBytes ?: 0L,
            isNativeGoogleAuth = true
        )
        val tokens = CloudTokenBundle(
            accessToken = accessToken,
            refreshToken = null,
            expiresAtMillis = System.currentTimeMillis() + 50L * 60L * 1000L
        )
        oauthManager.saveAccountAndTokens(account, tokens)
        _accounts.value = oauthManager.loadAccounts()
        account
    }

    suspend fun completeOAuthRedirect(uri: Uri): Result<CloudAccount> = runCatching {
        val (provider, tokens) = oauthManager.handleRedirectUri(uri).getOrThrow()
        val account = when (provider) {
            CloudProvider.GOOGLE_DRIVE -> googleDriveClient.fetchAccountProfile(tokens.accessToken).getOrThrow()
            CloudProvider.ONEDRIVE -> oneDriveClient.fetchAccountProfile(tokens.accessToken).getOrThrow()
        }
        oauthManager.saveAccountAndTokens(account, tokens)
        _accounts.value = oauthManager.loadAccounts()
        account
    }

    fun disconnectAccount(accountId: String) {
        oauthManager.removeAccount(accountId)
        _accounts.value = oauthManager.loadAccounts()
    }

    suspend fun listFiles(
        account: CloudAccount,
        folderId: String,
        searchQuery: String = ""
    ): Result<List<CloudFileItem>> = withValidToken(account) { token ->
        when (account.provider) {
            CloudProvider.GOOGLE_DRIVE -> googleDriveClient.listFiles(token, folderId, searchQuery)
            CloudProvider.ONEDRIVE -> oneDriveClient.listFiles(token, folderId, searchQuery)
        }
    }

    suspend fun createFolder(
        account: CloudAccount,
        parentId: String,
        folderName: String
    ): Result<CloudFileItem> = withValidToken(account) { token ->
        when (account.provider) {
            CloudProvider.GOOGLE_DRIVE -> googleDriveClient.createFolder(token, parentId, folderName)
            CloudProvider.ONEDRIVE -> oneDriveClient.createFolder(token, parentId, folderName)
        }
    }

    suspend fun uploadFile(
        account: CloudAccount,
        parentId: String,
        localFile: File
    ): Result<CloudFileItem> = withValidToken(account) { token ->
        val ext = localFile.extension.lowercase(Locale.ROOT)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        when (account.provider) {
            CloudProvider.GOOGLE_DRIVE -> googleDriveClient.uploadFile(token, parentId, localFile, mime)
            CloudProvider.ONEDRIVE -> oneDriveClient.uploadFile(token, parentId, localFile)
        }
    }

    suspend fun downloadFile(
        account: CloudAccount,
        item: CloudFileItem,
        destinationDir: File,
        onProgress: ((Float) -> Unit)? = null
    ): Result<File> = withValidToken(account) { token ->
        when (account.provider) {
            CloudProvider.GOOGLE_DRIVE -> googleDriveClient.downloadFile(token, item, destinationDir, onProgress)
            CloudProvider.ONEDRIVE -> oneDriveClient.downloadFile(token, item, destinationDir, onProgress)
        }
    }

    suspend fun renameFile(
        account: CloudAccount,
        fileId: String,
        newName: String
    ): Result<Unit> = withValidToken(account) { token ->
        when (account.provider) {
            CloudProvider.GOOGLE_DRIVE -> googleDriveClient.renameFile(token, fileId, newName)
            CloudProvider.ONEDRIVE -> oneDriveClient.renameFile(token, fileId, newName)
        }
    }

    suspend fun deleteFile(
        account: CloudAccount,
        fileId: String
    ): Result<Unit> = withValidToken(account) { token ->
        when (account.provider) {
            CloudProvider.GOOGLE_DRIVE -> googleDriveClient.deleteFile(token, fileId)
            CloudProvider.ONEDRIVE -> oneDriveClient.deleteFile(token, fileId)
        }
    }

    private suspend fun <T> withValidToken(
        account: CloudAccount,
        block: suspend (accessToken: String) -> Result<T>
    ): Result<T> {
        val stored = oauthManager.loadTokens(account.id)
            ?: return Result.failure(IllegalStateException("Phiên đăng nhập không tồn tại. Vui lòng đăng nhập lại."))

        val activeToken = if (stored.isExpired()) {
            if (account.isNativeGoogleAuth && account.email.isNotBlank()) {
                val authResult = NativeGoogleAuthHelper.authorizeDriveAccess(appContext, account.email)
                    .getOrElse { err ->
                        return Result.failure(IllegalStateException(NativeGoogleAuthHelper.formatAuthErrorMessage(err)))
                    }
                val freshToken = authResult.accessToken?.takeIf { !authResult.hasResolution() && it.isNotBlank() }
                    ?: return Result.failure(IllegalStateException("Phiên Google Drive đã hết hạn. Vui lòng chọn lại tài khoản Google."))
                val updatedBundle = CloudTokenBundle(
                    accessToken = freshToken,
                    refreshToken = null,
                    expiresAtMillis = System.currentTimeMillis() + 50L * 60L * 1000L
                )
                oauthManager.saveAccountAndTokens(account, updatedBundle)
                freshToken
            } else {
                val refresh = stored.refreshToken
                    ?: return Result.failure(IllegalStateException("Phiên ${account.provider.displayName} đã hết hạn. Vui lòng kết nối lại."))
                val refreshed = oauthManager.refreshAccessToken(account.provider, refresh).getOrElse {
                    return Result.failure(it)
                }
                oauthManager.saveAccountAndTokens(account, refreshed)
                refreshed.accessToken
            }
        } else {
            stored.accessToken
        }
        return block(activeToken)
    }
}
