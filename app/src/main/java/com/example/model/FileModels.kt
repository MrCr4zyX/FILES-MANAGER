package com.example.model

import java.util.Locale

enum class FileCategory {
    FOLDER,
    IMAGE,
    VIDEO,
    AUDIO,
    DOCUMENT,
    ARCHIVE,
    CODE,
    APK,
    OTHER;

    companion object {
        private val imageExtensions = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg"
        )
        private val videoExtensions = setOf(
            "mp4", "mkv", "avi", "mov", "webm", "flv", "wmv", "3gp", "m4v"
        )
        private val audioExtensions = setOf(
            "mp3", "wav", "flac", "aac", "ogg", "m4a", "opus", "wma", "amr"
        )
        private val documentExtensions = setOf(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "rtf", "csv", "epub", "odt", "mobi"
        )
        private val archiveExtensions = setOf(
            "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso"
        )
        private val codeExtensions = setOf(
            "kt", "java", "xml", "json", "yaml", "yml", "html", "css", "js", "ts",
            "py", "c", "cpp", "h", "sh", "gradle", "kts", "sql", "log", "ini", "conf", "properties"
        )

        fun fromFile(isDirectory: Boolean, extension: String, mimeType: String?): FileCategory {
            if (isDirectory) return FOLDER
            val ext = extension.lowercase(Locale.ROOT)
            return when {
                ext == "apk" || ext == "aab" -> APK
                ext in imageExtensions || mimeType?.startsWith("image/") == true -> IMAGE
                ext in videoExtensions || mimeType?.startsWith("video/") == true -> VIDEO
                ext in audioExtensions || mimeType?.startsWith("audio/") == true -> AUDIO
                ext in codeExtensions -> CODE
                ext in documentExtensions || mimeType?.startsWith("text/") == true || mimeType == "application/pdf" -> DOCUMENT
                ext in archiveExtensions -> ARCHIVE
                else -> OTHER
            }
        }
    }
}

data class FileItem(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val childCount: Int,
    val extension: String,
    val mimeType: String,
    val category: FileCategory,
    val isHidden: Boolean,
    val canRead: Boolean,
    val canWrite: Boolean,
    val permissionsLabel: String = if (isDirectory) {
        if (canWrite) "drw" else "dr-"
    } else {
        if (canWrite) "-rw" else "-r-"
    }
) {
    val isTextPreviewable: Boolean
        get() = !isDirectory && (
            category == FileCategory.CODE ||
                extension.lowercase(Locale.ROOT) in setOf("txt", "md", "csv", "log", "json", "xml")
            )

    val isImagePreviewable: Boolean
        get() = !isDirectory && category == FileCategory.IMAGE && extension.lowercase(Locale.ROOT) != "svg"

    val isVideoPreviewable: Boolean
        get() = !isDirectory && category == FileCategory.VIDEO

    val isAudioPreviewable: Boolean
        get() = !isDirectory && category == FileCategory.AUDIO

    val isInAppPreviewable: Boolean
        get() = isImagePreviewable || isVideoPreviewable || isAudioPreviewable || isTextPreviewable
}

data class StorageSummary(
    val rootPath: String,
    val rootLabel: String,
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long,
    val isFullStorageAccess: Boolean
) {
    val usedFraction: Float
        get() = if (totalBytes > 0L) {
            (usedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
}

data class CategoryCounts(
    val images: Int = 0,
    val audio: Int = 0,
    val videos: Int = 0,
    val books: Int = 0,
    val apps: Int = 0,
    val isScanning: Boolean = false
)

enum class ViewPreset(
    val labelVi: String,
    val style: ViewStyle,
    val density: ViewDensity
) {
    ICON_LARGE("Biểu tượng lớn", ViewStyle.ICON_GRID, ViewDensity.LARGE),
    ICON_MEDIUM("Biểu tượng trung bình", ViewStyle.ICON_GRID, ViewDensity.MEDIUM),
    ICON_SMALL("Biểu tượng nhỏ", ViewStyle.ICON_GRID, ViewDensity.SMALL),
    LIST_LARGE("Danh sách lớn", ViewStyle.COMPACT_LIST, ViewDensity.LARGE),
    LIST_MEDIUM("Danh sách trung bình", ViewStyle.COMPACT_LIST, ViewDensity.MEDIUM),
    LIST_SMALL("Danh sách nhỏ", ViewStyle.COMPACT_LIST, ViewDensity.SMALL),
    DETAIL_LARGE("Chi tiết lớn", ViewStyle.DETAIL_LIST, ViewDensity.LARGE),
    DETAIL_MEDIUM("Chi tiết trung bình", ViewStyle.DETAIL_LIST, ViewDensity.MEDIUM),
    DETAIL_SMALL("Chi tiết nhỏ", ViewStyle.DETAIL_LIST, ViewDensity.SMALL)
}

enum class ViewStyle {
    ICON_GRID,
    COMPACT_LIST,
    DETAIL_LIST
}

enum class ViewDensity {
    LARGE,
    MEDIUM,
    SMALL
}

enum class SortOption(val labelVi: String) {
    NAME("Tên"),
    TYPE("Kiểu"),
    SIZE("Kích thước"),
    DATE("Ngày sửa")
}

enum class SortDirection(val labelVi: String) {
    ASCENDING("Tăng dần"),
    DESCENDING("Giảm dần")
}

enum class ThemeMode(val labelVi: String) {
    SYSTEM("Theo hệ thống"),
    LIGHT("Giao diện sáng"),
    DARK("Giao diện tối")
}

enum class ClipboardOperation {
    COPY,
    MOVE
}

data class ClipboardState(
    val sourcePaths: Set<String>,
    val operation: ClipboardOperation,
    val sourceTabTitle: String
)

enum class QuickFilter(val labelVi: String) {
    IMAGES("Hình"),
    AUDIO("Nhạc"),
    VIDEOS("Phim"),
    DOCUMENTS("Sách"),
    APPS("APP"),
    ARCHIVES("Tệp nén"),
    CODE("Mã nguồn")
}

enum class TabKind {
    HOMEPAGE,
    DIRECTORY,
    CATEGORY,
    RECYCLE_BIN,
    ANALYZER,
    CLEANER
}

enum class CleanerCategory(
    val titleVi: String,
    val subtitleVi: String,
    val selectedByDefault: Boolean
) {
    APP_CACHE_AND_TRASH(
        titleVi = "Bộ nhớ đệm & Thùng rác",
        subtitleVi = "Cache tạm của ứng dụng và tệp trong Recycle Bin",
        selectedByDefault = true
    ),
    TEMP_AND_LOGS(
        titleVi = "Tệp tạm & Nhật ký",
        subtitleVi = "Tệp .tmp, .log, .bak, .cache và ảnh thu nhỏ dư thừa",
        selectedByDefault = true
    ),
    EMPTY_FOLDERS(
        titleVi = "Thư mục rỗng",
        subtitleVi = "Thư mục không chứa tệp tin (bỏ qua thư mục hệ thống)",
        selectedByDefault = true
    ),
    REDUNDANT_APKS(
        titleVi = "Gói cài đặt APK cũ",
        subtitleVi = "Tệp .apk còn lưu trên bộ nhớ — kiểm tra trước khi xóa",
        selectedByDefault = false
    ),
    DUPLICATE_FILES(
        titleVi = "Bản sao trùng lặp",
        subtitleVi = "Tệp có nội dung giống hệt nhau (giữ lại 1 bản gốc)",
        selectedByDefault = false
    )
}

data class CleanerItem(
    val path: String,
    val name: String,
    val parentPath: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val category: CleanerCategory
)

data class CleanerGroup(
    val category: CleanerCategory,
    val items: List<CleanerItem>
) {
    val totalBytes: Long get() = items.sumOf { it.sizeBytes }
}

data class CleanerState(
    val isScanning: Boolean = false,
    val isCleaning: Boolean = false,
    val hasScanned: Boolean = false,
    val scannedFilesCount: Int = 0,
    val groups: List<CleanerGroup> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val lastFreedBytes: Long = 0L,
    val lastDeletedCount: Int = 0
) {
    val totalJunkBytes: Long get() = groups.sumOf { it.totalBytes }
    val totalJunkCount: Int get() = groups.sumOf { it.items.size }
    val selectedBytes: Long
        get() = groups.asSequence()
            .flatMap { it.items.asSequence() }
            .filter { selectedPaths.contains(it.path) }
            .sumOf { it.sizeBytes }
    val selectedCount: Int get() = selectedPaths.size
}

data class MediaFolderGroup(
    val folderPath: String,
    val displayName: String,
    val itemCount: Int,
    val coverItem: FileItem
)

data class WorkspaceTab(
    val id: String,
    val kind: TabKind,
    val title: String,
    val rootPath: String = "",
    val rootLabel: String = "",
    val currentPath: String = "",
    val quickFilter: QuickFilter? = null,
    val selectedFolderGroupPath: String? = null,
    val items: List<FileItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false
) {
    val isClosable: Boolean get() = kind != TabKind.HOMEPAGE
    val supportsFolderGrouping: Boolean
        get() = kind == TabKind.CATEGORY &&
            (quickFilter == QuickFilter.IMAGES || quickFilter == QuickFilter.VIDEOS)
    val displayedItems: List<FileItem>
        get() {
            val groupPath = selectedFolderGroupPath
            if (!supportsFolderGrouping || groupPath.isNullOrBlank()) return items
            return items.filter { java.io.File(it.path).parent == groupPath }
        }
    val canNavigateUp: Boolean
        get() = kind == TabKind.DIRECTORY &&
            currentPath.isNotBlank() &&
            rootPath.isNotBlank() &&
            java.io.File(currentPath).absolutePath != java.io.File(rootPath).absolutePath
}

data class StorageFolderStat(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val itemCount: Int
)

enum class FolderColorPreset(
    val labelVi: String,
    val colorHex: Long
) {
    GREEN("Lục", 0xFF8BC34A),
    GOLD("Vàng", 0xFFF5B700),
    BLUE("Lam", 0xFF29B6F6),
    ORANGE("Cam", 0xFFFB8C00),
    PURPLE("Tím", 0xFFAB47BC),
    CORAL("Đỏ", 0xFFEF5350),
    TEAL("Ngọc", 0xFF26A69A),
    SILVER("Bạc", 0xFF90A4AE)
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val viewPreset: ViewPreset = ViewPreset.DETAIL_LARGE,
    val sortOption: SortOption = SortOption.DATE,
    val sortDirection: SortDirection = SortDirection.DESCENDING,
    val showHiddenFiles: Boolean = false,
    val atmosphericBackground: Boolean = true,
    val customWallpaperPath: String? = null,
    val backgroundBlurDp: Float = 8f,
    val folderColor: FolderColorPreset = FolderColorPreset.GREEN,
    val favoritePaths: Set<String> = emptySet()
)
