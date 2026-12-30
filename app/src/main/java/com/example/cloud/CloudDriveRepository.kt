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
 * Repository managing Google Drive OAuth sessions and file operations.
 */
class CloudDriveRepository(context: Context) {

    private val appContext = context.applicationContext
    private val httpClient = CloudOAuthManager.defaultOkHttpClient()
    val oauthManager = CloudOAuthManager(appContext, httpClient)
    private val googleDriveClient = GoogleDriveClient(httpClient)

    private val _accounts = MutableStateFlow(oauthManager.loadAccounts())
    val accounts: StateFlow<List<CloudAccount>> = _accounts.asStateFlow()
    private val refreshMutex = Mutex()

    fun isProviderConfigured(provider: CloudProvider): Boolean =
        provider == CloudProvider.GOOGLE_DRIVE

    fun startOAuth(provider: CloudProvider): Result<PendingOAuthRequest> =
        oauthManager.beginAuthorization(provider)

    suspend fun completeNativeGoogleDriveSignIn(
        selectedEmail: String,
        accessToken: String
    ): Result<CloudAccount> = runCatching {
        val fetched = googleDriveClient.fetchAccountProfile(accessToken).getOrElse { err ->
            // Clear potentially bad/stale token and credential cache so the next attempt starts clean.
            NativeGoogleAuthHelper.clearCachedToken(appContext, accessToken)
            NativeGoogleAuthHelper.clearCredentialState(appContext)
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
        val account = googleDriveClient.fetchAccountProfile(tokens.accessToken).getOrThrow()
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
        googleDriveClient.listFiles(token, folderId, searchQuery)
    }

    suspend fun listFilesPage(
        account: CloudAccount,
        folderId: String,
        searchQuery: String = "",
        pageToken: String? = null,
        pageSize: Int = 100
    ): Result<CloudDrivePage> = withValidToken(account) { token ->
        googleDriveClient.listFilesPage(token, folderId, searchQuery, pageToken, pageSize)
    }

    suspend fun createFolder(
        account: CloudAccount,
        parentId: String,
        folderName: String
    ): Result<CloudFileItem> = withValidToken(account) { token ->
        googleDriveClient.createFolder(token, parentId, folderName)
    }

    suspend fun uploadFile(
        account: CloudAccount,
        parentId: String,
        localFile: File,
        onProgress: ((uploadedBytes: Long, totalBytes: Long) -> Unit)? = null
    ): Result<CloudFileItem> = withValidToken(account) { token ->
        val ext = localFile.extension.lowercase(Locale.ROOT)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        googleDriveClient.uploadFile(token, parentId, localFile, mime, onProgress)
    }

    suspend fun uploadUriStream(
        account: CloudAccount,
        parentId: String,
        uri: Uri,
        fileName: String,
        mimeType: String,
        totalBytes: Long,
        existingSessionUrl: String? = null,
        onSessionCreated: ((String) -> Unit)? = null,
        onProgress: ((uploadedBytes: Long, totalBytes: Long) -> Unit)? = null
    ): Result<CloudFileItem> = withValidToken(account) { token ->
        val stream = appContext.contentResolver.openInputStream(uri)
            ?: return@withValidToken Result.failure(IllegalStateException("Không thể đọc tệp đã chọn."))
        stream.use { input ->
            googleDriveClient.uploadStreamResumable(
                accessToken = token,
                parentId = parentId,
                fileName = fileName,
                mimeType = mimeType,
                totalBytes = totalBytes,
                inputStream = input,
                existingSessionUrl = existingSessionUrl,
                onSessionCreated = onSessionCreated,
                onProgress = onProgress
            )
        }
    }

    suspend fun downloadFile(
        account: CloudAccount,
        item: CloudFileItem,
        destinationDir: File,
        onProgress: ((Float) -> Unit)? = null
    ): Result<File> = withValidToken(account) { token ->
        val mime = item.effectiveMimeType
        // The normal Download action explicitly saves public media. Keep arbitrary destinations
        // on the legacy path, including private storage selected by future callers.
        val publicMedia = android.os.Build.VERSION.SDK_INT >= 29 &&
            destinationDir.name == "PRO_Files_Cloud" &&
            destinationDir.parentFile?.name.orEmpty() in setOf("Pictures", "Movies", "Music") &&
            (mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/"))
        if (publicMedia) googleDriveClient.downloadPublicMedia(appContext, token, item, onProgress)
        else {
            // Retry only the ordinary download path on transient network/EOF failures.
            // The client deletes its incomplete .part before retrying. Never append bytes
            // from unrelated responses without a server validator, and do not retry auth errors.
            var result = googleDriveClient.downloadFile(token, item, destinationDir, onProgress)
            for (attempt in 1..2) {
                val error = result.exceptionOrNull()
                if (error !is java.net.SocketTimeoutException && error !is java.net.SocketException &&
                    error !is java.io.EOFException && error !is java.net.ProtocolException) break
                kotlinx.coroutines.delay(750L * attempt)
                onProgress?.invoke(0f)
                result = googleDriveClient.downloadFile(token, item, destinationDir, onProgress)
            }
            result
        }
    }

    suspend fun renameFile(
        account: CloudAccount,
        fileId: String,
        newName: String
    ): Result<Unit> = withValidToken(account) { token ->
        googleDriveClient.renameFile(token, fileId, newName)
    }

    suspend fun deleteFile(
        account: CloudAccount,
        fileId: String
    ): Result<Unit> = withValidToken(account) { token ->
        googleDriveClient.deleteFile(token, fileId)
    }

    suspend fun getValidAccessToken(account: CloudAccount): Result<String> =
        resolveAccessToken(account, forceRefresh = false, previousToken = null)

    suspend fun fetchTextPreview(
        account: CloudAccount,
        item: CloudFileItem
    ): Result<String> = withValidToken(account) { token ->
        googleDriveClient.fetchTextPreview(token, item)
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
