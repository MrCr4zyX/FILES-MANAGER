package com.example.installer

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipFile as ApkZip

internal object AdvancedPackageEngine {
    private const val APK_LIMIT = 4L * 1024 * 1024 * 1024
    private const val OBB_LIMIT = 20L * 1024 * 1024 * 1024
    private const val MANIFEST_LIMIT = 4 * 1024 * 1024
    val packageExtensions = setOf("apks", "xapk", "apkm")
    data class Part(val original: String, val file: File, val info: ApkManifestReader.Info)
    data class Expansion(val entry: String, val name: String, val size: Long)
    data class Plan(
        val source: File, val sourceSize: Long, val sourceModified: Long, val stage: File,
        val allCount: Int, val selected: List<Part>, val base: Part, val title: String,
        val installedVersion: String?, val obbs: List<Expansion>, val encrypted: Boolean,
        val variant: String, val signerStatus: String
    ) {
        val totalBytes get() = selected.sumOf { it.file.length() }
        fun cleanup() { stage.deleteRecursively() }
    }

    private suspend fun copyBounded(input: InputStream, output: OutputStream, expected: Long) {
        val buffer = ByteArray(128 * 1024)
        var count = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            count += read
            check(count <= expected) { "Dữ liệu vượt kích thước khai báo." }
            output.write(buffer, 0, read)
        }
        check(count == expected) { "Dữ liệu không đầy đủ." }
    }

    private suspend fun manifest(apk: File): ApkManifestReader.Info {
        ApkZip(apk).use { zip ->
            val entry = zip.getEntry("AndroidManifest.xml") ?: error("APK thiếu AndroidManifest.xml.")
            require(entry.size in 1..MANIFEST_LIMIT.toLong()) { "Manifest không hợp lệ." }
            val out = java.io.ByteArrayOutputStream(entry.size.toInt())
            zip.getInputStream(entry).use { copyBounded(it, out, entry.size) }
            return ApkManifestReader.parse(out.toByteArray())
        }
    }

    @Suppress("DEPRECATION")
    suspend fun analyze(context: Context, source: File, password: CharArray?): Plan = withContext(Dispatchers.IO) {
        require(source.isFile && source.canRead()) { "Không đọc được gói." }
        val extension = source.extension.lowercase(Locale.ROOT)
        require(extension in packageExtensions) { "Chỉ hỗ trợ APKS, XAPK, APKM dạng ZIP." }
        val sourceSize = source.length()
        val sourceModified = source.lastModified()
        val root = File(context.cacheDir, "advanced_packages").apply { mkdirs() }
        // Stage directories older than two days can only be abandoned analysis cache.
        root.listFiles()?.filter { it.isDirectory && System.currentTimeMillis() - it.lastModified() > 172800000L }
            ?.forEach { it.deleteRecursively() }
        val stage = File(root, UUID.randomUUID().toString()).apply { check(mkdir()) }
        try {
            ZipFile(source, password).use { zip ->
                val headers = zip.fileHeaders
                require(headers.size in 1..4096) { "Gói có quá nhiều mục hoặc không hợp lệ." }
                require(headers.map { it.fileName }.distinct().size == headers.size) { "Gói có tên mục trùng nhau." }
                val encrypted = zip.isEncrypted
                require(!encrypted || (password != null && password.isNotEmpty())) { "Gói được mã hóa; nhập mật khẩu ZIP để phân tích." }
                val apkHeaders = headers.filter { !it.isDirectory && it.fileName.endsWith(".apk", true) }
                require(apkHeaders.size in 1..128) { "Không có APK hợp lệ hoặc có quá nhiều APK." }
                require(apkHeaders.all { it.uncompressedSize in 1..APK_LIMIT }) { "Kích thước APK không hợp lệ." }
                val total = apkHeaders.sumOf { it.uncompressedSize }
                require(total <= APK_LIMIT && StatFs(stage.path).availableBytes >= total + 16L * 1024 * 1024) {
                    "Gói lớn hơn 4 GiB hoặc thiếu bộ nhớ trống để phân tích."
                }
                val parts = apkHeaders.mapIndexed { index, header ->
                    currentCoroutineContext().ensureActive()
                    // Archive paths are never used as filesystem destinations.
                    val dest = File(stage, "part_$index.apk")
                    zip.getInputStream(header).use { input ->
                        dest.outputStream().buffered().use { output -> copyBounded(input, output, header.uncompressedSize) }
                    }
                    Part(header.fileName, dest, manifest(dest))
                }
                val bases = parts.filter { it.info.split.isEmpty() }
                val universalPart = if (bases.size > 1) bases.singleOrNull {
                    it.original.substringAfterLast('/').equals("universal.apk", true)
                } else null
                // Bundletool can also include separate standalone/instant variants. Only use
                // splits/ if this cohort has exactly one manifest base; ambiguous variants fail.
                val bundletool = parts.filter { it.original.replace('\\', '/').startsWith("splits/") }
                    .takeIf { bases.size > 1 && it.count { part -> part.info.split.isEmpty() } == 1 }
                val candidates = when {
                    universalPart != null -> listOf(universalPart)
                    bundletool != null -> bundletool
                    else -> parts
                }
                if (bases.size > 1) {
                    val target = candidates.first().info
                    require(parts.all { it.info.packageName == target.packageName &&
                        it.info.versionCode == target.versionCode && it.info.versionMajor == target.versionMajor }) {
                        "Các biến thể trong gói không cùng ứng dụng/phiên bản."
                    }
                }
                val selected = SplitSelection.select(candidates.map { it.info }, Build.SUPPORTED_ABIS, context.resources.displayMetrics.densityDpi)
                    .map { candidates[it] }
                val base = selected.single { it.info.split.isEmpty() }
                val pkg = base.info.packageName
                // OBB export only for well-formed expansion names belonging to the selected package.
                val obbHeaders = headers.filter { !it.isDirectory && it.fileName.endsWith(".obb", true) }
                require(obbHeaders.size <= 16 && obbHeaders.all { it.uncompressedSize in 1..OBB_LIMIT } &&
                    obbHeaders.sumOf { it.uncompressedSize } <= OBB_LIMIT) { "Dữ liệu OBB vượt giới hạn." }
                val obbs = obbHeaders.map { h ->
                    val name = h.fileName.replace('\\', '/').substringAfterLast('/')
                    require(Regex("(main|patch)\\.\\d+\\.${Regex.escape(pkg)}\\.obb").matches(name)) { "Tên OBB không thuộc package $pkg." }
                    Expansion(h.fileName, name, h.uncompressedSize)
                }
                require(obbs.map { it.name }.distinct().size == obbs.size) { "OBB trùng tên." }
                check(source.length() == sourceSize && source.lastModified() == sourceModified) { "Gói nguồn đã thay đổi." }
                val manager = context.packageManager
                val meta = runCatching { manager.getPackageArchiveInfo(base.file.path, 0) }.getOrNull()
                val label = runCatching {
                    meta?.applicationInfo?.let {
                        it.sourceDir = base.file.path; it.publicSourceDir = base.file.path
                        manager.getApplicationLabel(it).toString()
                    }
                }.getOrNull() ?: pkg
                val signatureFlags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
                val baseSigned = runCatching { manager.getPackageArchiveInfo(base.file.path, signatureFlags) }.getOrNull()
                val installedInfo = runCatching { manager.getPackageInfo(pkg, signatureFlags) }.getOrNull()
                fun signers(info: android.content.pm.PackageInfo?): Set<String> {
                    val values = if (Build.VERSION.SDK_INT >= 28) info?.signingInfo?.apkContentsSigners else info?.signatures
                    return values.orEmpty().map { signature ->
                        java.security.MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                            .joinToString("") { "%02x".format(it.toInt() and 255) }
                    }.toSet()
                }
                val baseSigners = signers(baseSigned)
                val oldSigners = signers(installedInfo)
                val signerStatus = when {
                    baseSigners.isEmpty() -> "Chưa đọc được chứng thư APK gốc; Android sẽ xác minh."
                    oldSigners.isNotEmpty() && oldSigners != baseSigners -> "Chứng thư APK gốc khác bản đã cài; Android sẽ kiểm tra chữ ký và lịch sử xoay khóa."
                    oldSigners.isNotEmpty() -> "Chứng thư APK gốc trùng bản đã cài; Android vẫn xác minh tất cả split."
                    else -> "Đã đọc chứng thư APK gốc; Android sẽ xác minh tất cả split."
                }
                val installed = installedInfo?.versionName ?: runCatching { manager.getPackageInfo(pkg, 0).versionName }.getOrNull()
                parts.filter { it !in selected }.forEach { it.file.delete() }
                Plan(source, sourceSize, sourceModified, stage, parts.size, selected, base, label, installed, obbs, encrypted,
                    if (universalPart != null) "universal" else if (bundletool != null) "bundletool splits" else "single set", signerStatus)
            }
        } catch (t: Throwable) { stage.deleteRecursively(); throw t }
    }

    suspend fun exportExpansion(context: Context, plan: Plan, expansion: Expansion, uri: Uri, password: CharArray?) =
        withContext(Dispatchers.IO) {
            check(plan.source.length() == plan.sourceSize && plan.source.lastModified() == plan.sourceModified) { "Gói nguồn đã thay đổi; phân tích lại." }
            require(expansion in plan.obbs)
            ZipFile(plan.source, password).use { zip ->
                val h = zip.fileHeaders.singleOrNull { it.fileName == expansion.entry && it.uncompressedSize == expansion.size }
                    ?: error("OBB không còn khớp.")
                // CreateDocument grants access only to the user's selected file. Never bypass scoped storage.
                zip.getInputStream(h).use { input ->
                    val output = context.contentResolver.openOutputStream(uri, "w") ?: error("Không mở được tệp đích.")
                    output.use { copyBounded(input, it, expansion.size) }
                }
            }
        }
}
