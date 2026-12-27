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
    ),
    ONEDRIVE(
        id = "onedrive",
        displayName = "Microsoft OneDrive",
        subtitleVi = "Lưu trữ đám mây Microsoft (Graph API)",
        redirectUri = "com.aistudio.tepsach.vqmrkx://oauth/onedrive",
        scope = "Files.ReadWrite.All User.Read offline_access",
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
    val webUrl: String? = null
)

data class CloudBreadcrumb(
    val folderId: String,
    val title: String
)

data class CloudDriveUiState(
    val accounts: List<CloudAccount> = emptyList(),
    val activeAccountId: String? = null,
    val breadcrumbs: List<CloudBreadcrumb> = listOf(CloudBreadcrumb("root", "Thư mục gốc")),
    val items: List<CloudFileItem> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isAuthenticating: Boolean = false,
    val operationMessage: String? = null,
    val errorMessage: String? = null,
    val setupGuidanceProvider: CloudProvider? = null,
    val showGoogleSha1Dialog: Boolean = false
) {
    val activeAccount: CloudAccount?
        get() = accounts.firstOrNull { it.id == activeAccountId } ?: accounts.firstOrNull()

    val currentFolderId: String
        get() = breadcrumbs.lastOrNull()?.folderId ?: "root"
}

class CloudApiUnauthorizedException(message: String) : IllegalStateException(message)

class CloudApiForbiddenException(message: String, val isApiDisabled: Boolean = false) : IllegalStateException(message)
