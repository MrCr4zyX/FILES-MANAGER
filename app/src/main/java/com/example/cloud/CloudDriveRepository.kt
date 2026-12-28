package com.example.cloud

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val refreshMutex = Mutex()

    fun isProviderConfigured(provider: CloudProvider): Boolean =
        provider == CloudProvider.GOOGLE_DRIVE || oauthManager.isClientIdConfigured(provider)

    fun startOAuth(provider: CloudProvider): Result<PendingOAuthRequest> =
        oauthManager.beginAuthorization(provider)

    suspend fun completeNativeGoogleDriveSignIn(
        selectedEmail: String,
        accessToken: String
    ): Result<CloudAccount> = runCatching {
        val fetched = googleDriveClient.fetchAccountProfile(accessToken).getOrElse { err ->
            // Clear potentially bad/stale token so the next attempt fetches a fresh one from Google.
            NativeGoogleAuthHelper.clearCachedToken(appContext, accessToken)
            throw err
        }
        val effectiveEmail = fetched.email.takeIf { it.isNotBlank() }
            ?: selectedEmail.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Không xác định được email tài khoản Google.")
        val account = CloudAccount(
            id = "google_${effectiveEmail.lowercase(Locale.ROOT)}",
            provider = CloudProvider.GOOGLE_DRIVE,
            email = effectiveEmail,
            displayName = fetched.displayName.ifBlank { effectiveEmail },
            usedBytes = fetched.usedBytes,
            totalBytes = fetched.totalBytes,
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

    fun cancelPendingOAuth() {
        oauthManager.cancelPendingAuthorization()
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

    suspend fun disconnectAccount(accountId: String) {
        val account = _accounts.value.firstOrNull { it.id == accountId }
        val storedToken = oauthManager.loadTokens(accountId)?.accessToken
        oauthManager.removeAccount(accountId)
        _accounts.value = oauthManager.loadAccounts()
        if (account?.isNativeGoogleAuth == true) {
            if (!storedToken.isNullOrBlank()) {
                NativeGoogleAuthHelper.clearCachedToken(appContext, storedToken)
            }
            NativeGoogleAuthHelper.clearCredentialState(appContext)
        }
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
        val initialToken = resolveAccessToken(account, forceRefresh = false, previousToken = null)
            .getOrElse { return Result.failure(it) }

        val firstAttempt = block(initialToken)
        val error = firstAttempt.exceptionOrNull()
        if (error is CloudApiUnauthorizedException) {
            val refreshedToken = resolveAccessToken(
                account = account,
                forceRefresh = true,
                previousToken = initialToken
            ).getOrElse { return Result.failure(it) }
            return block(refreshedToken)
        }
        return firstAttempt
    }

    private suspend fun resolveAccessToken(
        account: CloudAccount,
        forceRefresh: Boolean,
        previousToken: String?
    ): Result<String> = refreshMutex.withLock {
        val stored = oauthManager.loadTokens(account.id)
            ?: return@withLock Result.failure(
                IllegalStateException("Phiên đăng nhập không tồn tại. Vui lòng đăng nhập lại.")
            )

        // If another coroutine already refreshed while we waited on the mutex, reuse the new token.
        val alreadyRefreshed = previousToken != null &&
            stored.accessToken != previousToken &&
            !stored.isExpired()
        if (!forceRefresh && !stored.isExpired() || alreadyRefreshed) {
            return@withLock Result.success(stored.accessToken)
        }

        if (account.isNativeGoogleAuth && account.email.isNotBlank()) {
            if (forceRefresh) {
                NativeGoogleAuthHelper.clearCachedToken(appContext, stored.accessToken)
            }
            val authResult = NativeGoogleAuthHelper.authorizeDriveAccess(appContext, account.email)
                .getOrElse { err ->
                    return@withLock Result.failure(
                        IllegalStateException(NativeGoogleAuthHelper.formatAuthErrorMessage(err))
                    )
                }
            val freshToken = authResult.accessToken
                ?.takeIf { !authResult.hasResolution() && it.isNotBlank() && NativeGoogleAuthHelper.hasDriveScope(authResult) }
                ?: return@withLock Result.failure(
                    IllegalStateException("Phiên Google Drive đã hết hạn hoặc thiếu quyền. Vui lòng chọn lại tài khoản Google.")
                )
            val updatedBundle = CloudTokenBundle(
                accessToken = freshToken,
                refreshToken = null,
                expiresAtMillis = System.currentTimeMillis() + 50L * 60L * 1000L
            )
            oauthManager.saveAccountAndTokens(account, updatedBundle)
            return@withLock Result.success(freshToken)
        }

        val refresh = stored.refreshToken
            ?: return@withLock Result.failure(
                IllegalStateException("Phiên ${account.provider.displayName} đã hết hạn. Vui lòng kết nối lại.")
            )
        val refreshed = oauthManager.refreshAccessToken(account.provider, refresh).getOrElse {
            return@withLock Result.failure(it)
        }
        oauthManager.saveAccountAndTokens(account, refreshed)
        Result.success(refreshed.accessToken)
    }
}
