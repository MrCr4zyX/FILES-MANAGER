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
        private val packageExtensions = setOf("apk", "aab", "apks", "xapk", "apkm")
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
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "rtf", "csv",
            "epub", "odt", "ods", "odp", "mobi", "azw", "azw3", "fb2", "djvu"
        )
        private val archiveExtensions = setOf(
            "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "iso", "jar"
        )
        private val codeExtensions = setOf(
            "kt", "java", "xml", "json", "yaml", "yml", "html", "css", "js", "ts",
            "py", "c", "cpp", "h", "sh", "gradle", "kts", "sql", "log", "ini", "conf", "properties"
        )

        fun fromFile(isDirectory: Boolean, extension: String, mimeType: String?): FileCategory {
            if (isDirectory) return FOLDER
            val ext = extension.lowercase(Locale.ROOT)
            return when {
                ext in packageExtensions -> APK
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
    val isPdfPreviewable: Boolean
        get() = !isDirectory && extension.lowercase(Locale.ROOT) == "pdf"

    val isWordPreviewable: Boolean
        get() = !isDirectory && extension.lowercase(Locale.ROOT) in setOf("doc", "docx", "odt", "rtf")

    val isExcelPreviewable: Boolean
        get() = !isDirectory && extension.lowercase(Locale.ROOT) in setOf("xls", "xlsx", "ods", "csv", "tsv")

    val isZipPreviewable: Boolean
        get() = !isDirectory && extension.lowercase(Locale.ROOT) in setOf("zip", "jar", "tar", "gz", "tgz", "7z", "rar", "apks", "xapk", "apkm", "aab")

    val isPptPreviewable: Boolean
        get() = !isDirectory && extension.lowercase(Locale.ROOT) in setOf("ppt", "pptx", "odp")

    val isEpubPreviewable: Boolean
        get() = !isDirectory && extension.lowercase(Locale.ROOT) == "epub"

    val isTextPreviewable: Boolean
        get() = !isDirectory && (
            category == FileCategory.CODE ||
                extension.lowercase(Locale.ROOT) in setOf("txt", "md", "log", "json", "xml")
            )

    val isImagePreviewable: Boolean
        get() = !isDirectory && category == FileCategory.IMAGE && extension.lowercase(Locale.ROOT) != "svg"

    val isGifImage: Boolean
        get() = !isDirectory && (
            extension.equals("gif", ignoreCase = true) ||
                mimeType.equals("image/gif", ignoreCase = true)
            )

    val isVideoPreviewable: Boolean
        get() = !isDirectory && category == FileCategory.VIDEO

    val isAudioPreviewable: Boolean
        get() = !isDirectory && category == FileCategory.AUDIO

    val isInstallablePackage: Boolean
        get() = !isDirectory && extension.lowercase(Locale.ROOT) in setOf("apk", "apks", "xapk", "apkm")

    val isApkIconExtractable: Boolean
        get() = !isDirectory && extension.lowercase(Locale.ROOT) == "apk"

    val isInAppPreviewable: Boolean
        get() = isImagePreviewable ||
            isVideoPreviewable ||
            isAudioPreviewable ||
            isPdfPreviewable ||
            isWordPreviewable ||
            isExcelPreviewable ||
            isPptPreviewable ||
            isEpubPreviewable ||
            isZipPreviewable ||
            isTextPreviewable
}

data class ZipEntryNode(
    val entryName: String,
    val displayName: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val compressedSizeBytes: Long
)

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
    GALLERY_GRID("Lưới ảnh", ViewStyle.GALLERY_GRID, ViewDensity.MEDIUM),
    WATERFALL("Thác nước", ViewStyle.WATERFALL, ViewDensity.MEDIUM),
    MODERN_LIST("Danh sách", ViewStyle.MODERN_LIST, ViewDensity.MEDIUM),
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
    GALLERY_GRID,
    WATERFALL,
    MODERN_LIST,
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
    APPS("APK"),
    ARCHIVES("Tệp nén"),
    CODE("Mã nguồn")
}

enum class TabKind {
    HOMEPAGE,
    DIRECTORY,
    CATEGORY,
    RECYCLE_BIN,
    ANALYZER,
    CLEANER,
    VIEW_ON_PC,
    CLOUD_DRIVE,
    APP_MANAGER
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
    val category: CleanerCategory,
    val lastModified: Long = 0L,
    val duplicateGroupId: String? = null,
    val isOriginalCopy: Boolean = false,
    val duplicateReason: String? = null,
    val duplicateSignature: String? = null
)

data class DuplicateCluster(
    val id: String,
    val signatureShort: String,
    val fileSizeBytes: Long,
    val reasonSummary: String,
    val originalFileName: String,
    val originalFilePath: String,
    val items: List<CleanerItem>
) {
    val redundantItems: List<CleanerItem>
        get() = items.filterNot { it.isOriginalCopy }
    val reclaimableBytes: Long
        get() = redundantItems.sumOf { it.sizeBytes }
}

data class CleanerGroup(
    val category: CleanerCategory,
    val items: List<CleanerItem>,
    val duplicateClusters: List<DuplicateCluster> = emptyList()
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

enum class DocumentSubFilter(
    val badgeLabel: String,
    val subtitleVi: String,
    val colorHex: Long,
    val extensions: Set<String>
) {
    DOC("DOC", "Word", 0xFF2196F3, setOf("doc", "docx", "odt", "rtf")),
    XLS("XLS", "Excel", 0xFF22C55E, setOf("xls", "xlsx", "csv", "ods")),
    PPT("PPT", "Slide", 0xFFFF7043, setOf("ppt", "pptx", "odp")),
    PDF("PDF", "PDF", 0xFFEF5350, setOf("pdf")),
    TXT("TXT", "Văn bản", 0xFFF5B700, setOf("txt", "md", "log", "xml", "json", "ini", "conf")),
    EBOOK("EBOOK", "Sách", 0xFF6366F1, setOf("epub", "mobi", "azw", "azw3", "fb2", "djvu"))
}

enum class ArchiveSubFilter(
    val label: String,
    val extensions: Set<String>
) {
    ZIP("ZIP", setOf("zip")),
    RAR("RAR", setOf("rar")),
    SEVEN_Z("7Z", setOf("7z")),
    TAR_GZ("TAR/GZ", setOf("tar", "gz", "tgz")),
    JAR("JAR", setOf("jar"))
}

enum class AnalyzeFilter(val labelVi: String) {
    INTERNAL("Bộ nhớ trong (Tất cả)"),
    DUPLICATES("Phân tích Tệp trùng lặp"),
    PICTURES("Phân tích Hình ảnh"),
    MUSIC("Phân tích Nhạc"),
    VIDEOS("Phân tích Video"),
    DOCUMENTS("Phân tích Tài liệu"),
    APPS("Phân tích Ứng dụng")
}

enum class DuplicateKeepRule(val labelVi: String) {
    OLDEST("Giữ bản cũ nhất"),
    NEWEST("Giữ bản mới nhất"),
    SHORTEST_NAME("Giữ tên gọn nhất"),
    MAIN_FOLDER("Ưu tiên thư mục chính")
}

enum class DuplicateSortOption(val labelVi: String) {
    RECLAIMABLE_DESC("Dung lượng dư ↓"),
    COUNT_DESC("Số bản sao ↓"),
    NEWEST_FIRST("Mới nhất")
}

enum class DuplicateMediaFilter(val labelVi: String) {
    ALL("Tất cả"),
    IMAGES("Ảnh"),
    VIDEOS("Video"),
    AUDIO("Nhạc"),
    DOCUMENTS("Tài liệu"),
    APPS("APK")
}

data class AnalyzeOverviewBreakdown(
    val imagesBytes: Long = 0L,
    val audioBytes: Long = 0L,
    val videosBytes: Long = 0L,
    val documentsBytes: Long = 0L,
    val appsBytes: Long = 0L,
    val othersBytes: Long = 0L,
    val totalStorageBytes: Long = 0L,
    val usedStorageBytes: Long = 0L,
    val filteredBytes: Long = 0L,
    val filteredFileCount: Int = 0
) {
    val usedPercent: Int
        get() = if (totalStorageBytes > 0L) {
            ((usedStorageBytes.toDouble() / totalStorageBytes.toDouble()) * 100.0)
                .toInt()
                .coerceIn(0, 100)
        } else {
            0
        }
}

data class ComprehensiveStorageAnalysis(
    val filter: AnalyzeFilter = AnalyzeFilter.INTERNAL,
    val overview: AnalyzeOverviewBreakdown = AnalyzeOverviewBreakdown(),
    val folderStats: List<StorageFolderStat> = emptyList(),
    val largeFiles: List<FileItem> = emptyList(),
    val recentFiles: List<FileItem> = emptyList(),
    val emptyFolders: List<FileItem> = emptyList(),
    val duplicateClusters: List<DuplicateCluster> = emptyList()
) {
    val totalFoldersBytes: Long get() = folderStats.sumOf { it.sizeBytes }
    val totalLargeFilesBytes: Long get() = largeFiles.sumOf { it.sizeBytes }
    val totalRecentFilesBytes: Long get() = recentFiles.sumOf { it.sizeBytes }
    val totalDuplicateReclaimableBytes: Long get() = duplicateClusters.sumOf { it.reclaimableBytes }
    val totalDuplicateRedundantCount: Int get() = duplicateClusters.sumOf { it.redundantItems.size }
}

data class MediaFolderGroup(
    val folderPath: String,
    val displayName: String,
    val itemCount: Int,
    val coverItem: FileItem
)

enum class SearchSizeFilter(
    val labelVi: String,
    val minBytes: Long? = null,
    val maxBytes: Long? = null
) {
    ALL("Mọi kích thước", null, null),
    SMALL("< 1 MB", null, 1024L * 1024L - 1L),
    MEDIUM("1 – 50 MB", 1024L * 1024L, 50L * 1024L * 1024L),
    LARGE("> 50 MB", 50L * 1024L * 1024L + 1L, null)
}

enum class SearchDateFilter(
    val labelVi: String,
    val maxAgeMillis: Long? = null
) {
    ALL("Mọi thời gian", null),
    TODAY("24 giờ", 24L * 60L * 60L * 1000L),
    WEEK("7 ngày", 7L * 24L * 60L * 60L * 1000L),
    MONTH("30 ngày", 30L * 24L * 60L * 60L * 1000L)
}

data class SearchFilterConfig(
    val category: FileCategory? = null,
    val sizeFilter: SearchSizeFilter = SearchSizeFilter.ALL,
    val dateFilter: SearchDateFilter = SearchDateFilter.ALL,
    val searchInContent: Boolean = false
) {
    val hasActiveFilter: Boolean
        get() = category != null ||
            sizeFilter != SearchSizeFilter.ALL ||
            dateFilter != SearchDateFilter.ALL ||
            searchInContent
}

enum class ConflictResolution(val labelVi: String) {
    OVERWRITE("Ghi đè"),
    KEEP_BOTH("Giữ cả hai"),
    SKIP("Bỏ qua")
}

data class FileConflictPreview(
    val sourcePath: String,
    val fileName: String,
    val isDirectory: Boolean,
    val sourceSizeBytes: Long,
    val sourceModified: Long,
    val existingSizeBytes: Long,
    val existingModified: Long
)

data class PendingPasteConflict(
    val sourcePaths: Set<String>,
    val destinationDirPath: String,
    val destinationLabel: String,
    val operation: ClipboardOperation,
    val conflicts: List<FileConflictPreview>,
    val resolvedOverrides: Map<String, ConflictResolution> = emptyMap(),
    val currentConflictIndex: Int = 0,
    val clearClipboardOnFinish: Boolean = true
) {
    val currentConflict: FileConflictPreview?
        get() = conflicts.getOrNull(currentConflictIndex)
    val remainingCount: Int
        get() = (conflicts.size - currentConflictIndex).coerceAtLeast(0)
}

data class FileOperationProgress(
    val title: String,
    val currentItemName: String = "",
    val processedItems: Int = 0,
    val totalItems: Int = 0,
    val bytesProcessed: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val isIndeterminate: Boolean = false,
    val canPause: Boolean = false,
    val isPaused: Boolean = false
) {
    val progressFraction: Float
        get() = when {
            totalBytes > 0L -> (bytesProcessed.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
            totalItems > 0 -> (processedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

data class PasteExecutionResult(
    val processedCount: Int,
    val skippedCount: Int,
    val destinationPath: String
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
    val selectedDocumentSubFilter: DocumentSubFilter? = null,
    val selectedArchiveSubFilter: ArchiveSubFilter? = null,
    val items: List<FileItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val searchFilter: SearchFilterConfig = SearchFilterConfig(),
    val directoryPageTotal: Int? = null
) {
    val isClosable: Boolean get() = kind != TabKind.HOMEPAGE
    val supportsFolderGrouping: Boolean
        get() = kind == TabKind.CATEGORY &&
            (quickFilter == QuickFilter.IMAGES || quickFilter == QuickFilter.VIDEOS)
    val supportsDocumentSubFilters: Boolean
        get() = kind == TabKind.CATEGORY && quickFilter == QuickFilter.DOCUMENTS
    val supportsArchiveSubFilters: Boolean
        get() = kind == TabKind.CATEGORY && quickFilter == QuickFilter.ARCHIVES
    val isShowingMediaGroupGrid: Boolean
        get() = supportsFolderGrouping && !isSearchActive && selectedFolderGroupPath == null
    val displayedItems: List<FileItem>
        get() = when {
            supportsFolderGrouping -> {
                val groupPath = selectedFolderGroupPath
                if (groupPath.isNullOrBlank() || groupPath == ALL_MEDIA_GROUP_KEY) {
                    items
                } else {
                    items.filter { java.io.File(it.path).parent == groupPath }
                }
            }
            supportsDocumentSubFilters -> {
                val docFilter = selectedDocumentSubFilter
                if (docFilter == null) {
                    items
                } else {
                    items.filter { it.extension.lowercase(Locale.ROOT) in docFilter.extensions }
                }
            }
            supportsArchiveSubFilters -> {
                val archiveFilter = selectedArchiveSubFilter
                if (archiveFilter == null) {
                    items
                } else {
                    items.filter { it.extension.lowercase(Locale.ROOT) in archiveFilter.extensions }
                }
            }
            else -> items
        }
    val canNavigateUp: Boolean
        get() = kind == TabKind.DIRECTORY &&
            currentPath.isNotBlank() &&
            rootPath.isNotBlank() &&
            java.io.File(currentPath).absolutePath != java.io.File(rootPath).absolutePath

    companion object {
        const val ALL_MEDIA_GROUP_KEY = "__ALL__"
    }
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
    val backgroundBlurDp: Float = 4f,
    val panelTransparency: Float = 30f,
    val panelBlur: Float = 4f,
    val folderColor: FolderColorPreset = FolderColorPreset.GREEN,
    val favoritePaths: Set<String> = emptySet(),
    val recentMediaFolderPaths: List<String> = emptyList(),
    val recentFilePaths: List<String> = emptyList(),
    val recentHistoryCleared: Boolean = false,
    val vaultPinHash: String? = null,
    val vaultBiometricEnabled: Boolean = false,
    val videoAutoPlayNext: Boolean = false,
    val imageCacheLimitMb: Int = com.example.util.ImageCacheManager.DEFAULT_LIMIT_MB
) {
    val isVaultLockedEnabled: Boolean get() = !vaultPinHash.isNullOrBlank()
}
