package com.example.cloud

enum class CloudProvider(
    val id: String,
    val displayName: String,
    val subtitleVi: String,
    val redirectUri: String,
    val scope: String,
    val rootFolderId: String
) {
    GOOGLE_DRIVE(
        id = "google",
        displayName = "Google Drive",
        subtitleVi = "Lưu trữ đám mây của Google (Drive API v3)",
        redirectUri = "com.aistudio.tepsach.vqmrkx://oauth/google",
        scope = "https://www.googleapis.com/auth/drive",
        rootFolderId = "root"
    );

    companion object {
        fun fromId(id: String?): CloudProvider? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

data class CloudAccount(
    val id: String,
    val provider: CloudProvider,
    val email: String,
    val displayName: String,
    val usedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val connectedAtMillis: Long = System.currentTimeMillis(),
    val isNativeGoogleAuth: Boolean = false
)

data class CloudTokenBundle(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtMillis: Long
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        nowMillis >= (expiresAtMillis - 60_000L)
}

data class CloudFileItem(
    val id: String,
    val name: String,
    val isFolder: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val mimeType: String,
    val parentId: String,
    val provider: CloudProvider,
    val webUrl: String? = null,
    val thumbnailUrl: String? = null,
    val isShortcut: Boolean = false,
    val shortcutTargetId: String? = null,
    val shortcutTargetMimeType: String? = null
) {
    /** Target file/folder ID when this item is a Google Drive shortcut; otherwise [id]. */
    val effectiveId: String
        get() = shortcutTargetId?.takeIf { it.isNotBlank() } ?: id

    /** Target MIME type when this item is a Google Drive shortcut; otherwise [mimeType]. */
    val effectiveMimeType: String
        get() = shortcutTargetMimeType?.takeIf { it.isNotBlank() } ?: mimeType

    /** True if this item is a real folder or a shortcut pointing to a folder. */
    val effectiveIsFolder: Boolean
        get() = isFolder || effectiveMimeType == GoogleDriveClient.FOLDER_MIME_TYPE

    /** True if this item is an animated GIF image by MIME type or filename extension. */
    val isGifImage: Boolean
        get() = !effectiveIsFolder && (
            effectiveMimeType.equals("image/gif", ignoreCase = true) ||
                name.substringAfterLast('.', "").equals("gif", ignoreCase = true)
            )
}

data class CloudBreadcrumb(
    val folderId: String,
    val title: String
)

data class CloudDrivePage(
    val items: List<CloudFileItem>,
    val nextPageToken: String? = null
)

enum class CloudUploadStatus {
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class CloudUploadTask(
    val id: String,
    val accountId: String,
    val folderId: String,
    val fileName: String,
    val totalBytes: Long,
    val uploadedBytes: Long = 0L,
    val status: CloudUploadStatus = CloudUploadStatus.RUNNING,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (uploadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class CloudDriveUiState(
    val accounts: List<CloudAccount> = emptyList(),
    val activeAccountId: String? = null,
    val activeAccessToken: String? = null,
    val breadcrumbs: List<CloudBreadcrumb> = listOf(CloudBreadcrumb("root", "Thư mục gốc")),
    val items: List<CloudFileItem> = emptyList(),
    val nextPageToken: String? = null,
    val isLoadingMore: Boolean = false,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isAuthenticating: Boolean = false,
    val operationMessage: String? = null,
    val downloadingItemId: String? = null,
    val downloadProgress: Float? = null,
    val errorMessage: String? = null,
    val setupGuidanceProvider: CloudProvider? = null,
    val showGoogleSha1Dialog: Boolean = false,
    val uploadTasks: List<CloudUploadTask> = emptyList(),
    val isUploadPanelMinimized: Boolean = false,
    val pendingDownloads: List<PendingDriveDownload> = emptyList()
) {
    val activeAccount: CloudAccount?
        get() = accounts.firstOrNull { it.id == activeAccountId } ?: accounts.firstOrNull()

    val currentFolderId: String
        get() = breadcrumbs.lastOrNull()?.folderId ?: "root"
}

class CloudApiUnauthorizedException(message: String) : IllegalStateException(message)

class CloudApiForbiddenException(message: String, val isApiDisabled: Boolean = false) : IllegalStateException(message)
