package com.example.data

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class InstalledAppRecord(
    val label: String, val pkg: String, val version: String, val paths: List<String>,
    val system: Boolean, val enabled: Boolean, val installedAt: Long, val updatedAt: Long,
    val apkBytes: Long
)
data class InstalledAppDetails(val permissions: List<Pair<String, Boolean>>, val appBytes: Long?,
    val dataBytes: Long?, val cacheBytes: Long?)
data class ApkBackup(val uri: Uri, val mime: String, val name: String, val location: String)

class InstalledAppRepository(context: Context) {
    private val ctx = context.applicationContext
    private val pm = ctx.packageManager

    @Suppress("DEPRECATION")
    suspend fun list(): List<InstalledAppRecord> = withContext(Dispatchers.IO) {
        pm.getInstalledPackages(0).mapNotNull { p ->
            currentCoroutineContext().ensureActive()
            runCatching {
                val app = p.applicationInfo ?: return@runCatching null
                val paths = listOf(app.sourceDir) + app.splitSourceDirs.orEmpty()
                InstalledAppRecord(app.loadLabel(pm).toString(), p.packageName,
                    p.versionName.orEmpty(), paths, (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    app.enabled, p.firstInstallTime, p.lastUpdateTime, paths.sumOf { File(it).length() })
            }.getOrNull()
        }.distinctBy { it.pkg }.sortedWith(compareBy({ it.label.lowercase(Locale.ROOT) }, { it.pkg }))
    }

    @Suppress("DEPRECATION")
    fun hasUsageAccess(): Boolean = runCatching {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    suspend fun usage(): Map<String, Long> = withContext(Dispatchers.IO) {
        if (!hasUsageAccess()) return@withContext emptyMap()
        val manager = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        manager.queryAndAggregateUsageStats(end - 30L * 86_400_000L, end)
            .mapValues { it.value.lastTimeUsed }
    }

    @Suppress("DEPRECATION")
    suspend fun details(pkg: String): InstalledAppDetails = withContext(Dispatchers.IO) {
        val p = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
        val permissions = p.requestedPermissions.orEmpty().mapIndexed { i, name ->
            name to (((p.requestedPermissionsFlags?.getOrNull(i) ?: 0) and
                PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0)
        }.sortedBy { it.first }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasUsageAccess()) {
            val stats = runCatching {
                val app = pm.getApplicationInfo(pkg, 0)
                ctx.getSystemService(StorageStatsManager::class.java)?.queryStatsForPackage(
                    app.storageUuid, pkg, Process.myUserHandle())
            }.getOrNull()
            InstalledAppDetails(permissions, stats?.appBytes, stats?.dataBytes, stats?.cacheBytes)
        } else {
            InstalledAppDetails(permissions, null, null, null)
        }
    }

    /** Export code only. No app data, system settings or private files. */
    @Suppress("DEPRECATION")
    suspend fun backup(record: InstalledAppRecord): ApkBackup = withContext(Dispatchers.IO) {
        val app = pm.getApplicationInfo(record.pkg, 0)
        val pkgInfo = pm.getPackageInfo(record.pkg, 0)
        val files = (listOf(app.sourceDir) + app.splitSourceDirs.orEmpty()).map(::File)
        require(files.isNotEmpty() && files.all { it.isFile && it.canRead() }) { "Không thể đọc APK." }
        val split = files.size > 1
        val mime = if (split) "application/zip" else "application/vnd.android.package-archive"
        val version = pkgInfo.versionName.orEmpty().replace(Regex("[^A-Za-z0-9._-]"), "_").take(40)
        val name = record.pkg + "_" + version + "_" + UUID.randomUUID().toString().take(8) + if (split) ".apks" else ".apk"
        val buffer = ByteArray(128 * 1024)
        suspend fun copy(src: File, output: OutputStream) {
            src.inputStream().use { input ->
                var bytes = 0L
                val expected = src.length()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    bytes += n
                }
                check(bytes == expected && src.length() == expected) { "APK đã thay đổi." }
            }
        }
        suspend fun write(output: OutputStream) {
            if (split) ZipOutputStream(output.buffered()).use { zip ->
                // APKs themselves are compressed; avoid wasting CPU compressing twice.
                zip.setLevel(java.util.zip.Deflater.NO_COMPRESSION)
                files.forEachIndexed { index, f ->
                    zip.putNextEntry(ZipEntry(if (index == 0) "base.apk" else "split_${index}_${f.name}"))
                    copy(f, zip); zip.closeEntry()
                }
            } else output.use { copy(files.first(), it) }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = ctx.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/PRO_Files_APK/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }) ?: error("Không tạo được tệp sao lưu.")
            try {
                write(resolver.openOutputStream(uri) ?: error("Không mở được tệp đích."))
                currentCoroutineContext().ensureActive()
                check(resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) > 0)
                ApkBackup(uri, mime, name, "Download/PRO_Files_APK/")
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        } else {
            val dir = File(ctx.getExternalFilesDir(null) ?: error("Thiếu bộ nhớ ứng dụng."), "APK_Backup")
            check(dir.isDirectory || dir.mkdirs())
            val f = File(dir, name)
            check(f.createNewFile())
            try {
                write(f.outputStream())
                currentCoroutineContext().ensureActive()
                ApkBackup(FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f), mime, name, dir.path)
            } catch (t: Throwable) { f.delete(); throw t }
        }
    }
}
