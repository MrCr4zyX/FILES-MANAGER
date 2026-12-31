package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.FolderColorPreset
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.model.ViewPreset
import com.example.audio.SavedAudioPlaylist
import com.example.network.ViewOnPcSettings
import com.example.util.ImageCacheManager
import com.example.util.WallpaperImageOptimizer
import com.example.util.WallpaperSaveResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tep_sach_preferences"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VIEW_PRESET = stringPreferencesKey("view_preset")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val SORT_DIRECTION = stringPreferencesKey("sort_direction")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden_files")
        val ATMOSPHERIC_BG = booleanPreferencesKey("atmospheric_bg")
        val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
        val PANEL_BLUR = androidx.datastore.preferences.core.floatPreferencesKey("panel_blur")
        val PANEL_TRANSPARENCY = androidx.datastore.preferences.core.floatPreferencesKey("panel_transparency")
        val BACKGROUND_BLUR_DP = floatPreferencesKey("background_blur_dp")
        val FOLDER_COLOR = stringPreferencesKey("folder_color")
        val FAVORITE_PATHS = stringSetPreferencesKey("favorite_paths")
        val RECENT_MEDIA_FOLDERS = stringPreferencesKey("recent_media_folders")
        val RECENT_FILES = stringPreferencesKey("recent_opened_files")
        val RECENT_HISTORY_CLEARED = booleanPreferencesKey("recent_history_cleared")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_BIOMETRIC_ENABLED = booleanPreferencesKey("vault_biometric_enabled")
        val SAVED_AUDIO_PLAYLISTS = stringPreferencesKey("saved_audio_playlists_json")
        val VIDEO_POSITIONS = stringPreferencesKey("video_resume_positions_json")
        val VIDEO_AUTO_PLAY_NEXT = booleanPreferencesKey("video_auto_play_next")
        val IMAGE_CACHE_LIMIT_MB = intPreferencesKey("image_cache_limit_mb")
        val VIEW_ON_PC_SETTINGS = stringPreferencesKey("view_on_pc_settings_json")
    }

    val preferencesFlow: Flow<UserPreferences> = context.userPreferencesDataStore.data.map { prefs ->
        val rawWallpaper = prefs[Keys.CUSTOM_WALLPAPER_PATH]?.takeIf { path ->
            path.isNotBlank() && File(path).exists()
        }
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK,
            viewPreset = prefs[Keys.VIEW_PRESET]?.let { runCatching { ViewPreset.valueOf(it) }.getOrNull() }
                ?: ViewPreset.DETAIL_LARGE,
            sortOption = prefs[Keys.SORT_OPTION]?.let { runCatching { SortOption.valueOf(it) }.getOrNull() }
                ?: SortOption.DATE,
            sortDirection = prefs[Keys.SORT_DIRECTION]?.let { runCatching { SortDirection.valueOf(it) }.getOrNull() }
                ?: SortDirection.DESCENDING,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: false,
            atmosphericBackground = prefs[Keys.ATMOSPHERIC_BG] ?: true,
            customWallpaperPath = rawWallpaper,
            panelBlur = (prefs[Keys.PANEL_BLUR] ?: 4f).coerceIn(0f, 10f),
            panelTransparency = (prefs[Keys.PANEL_TRANSPARENCY] ?: 30f).coerceIn(0f, 80f),
            backgroundBlurDp = (prefs[Keys.BACKGROUND_BLUR_DP] ?: 4f).coerceIn(0f, 10f),
            folderColor = prefs[Keys.FOLDER_COLOR]?.let { runCatching { FolderColorPreset.valueOf(it) }.getOrNull() }
                ?: FolderColorPreset.GREEN,
            favoritePaths = prefs[Keys.FAVORITE_PATHS] ?: emptySet(),
            recentMediaFolderPaths = prefs[Keys.RECENT_MEDIA_FOLDERS]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList(),
            recentFilePaths = prefs[Keys.RECENT_FILES]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList(),
            recentHistoryCleared = prefs[Keys.RECENT_HISTORY_CLEARED] ?: false,
            vaultPinHash = prefs[Keys.VAULT_PIN_HASH]?.takeIf { it.isNotBlank() },
            vaultBiometricEnabled = prefs[Keys.VAULT_BIOMETRIC_ENABLED] ?: false,
            videoAutoPlayNext = prefs[Keys.VIDEO_AUTO_PLAY_NEXT] ?: false,
            imageCacheLimitMb = ImageCacheManager.normalizeLimitMb(
                prefs[Keys.IMAGE_CACHE_LIMIT_MB] ?: ImageCacheManager.readSavedLimitMb(context)
            )
        )
    }

    suspend fun setPanelBlur(level: Float) {
        context.userPreferencesDataStore.edit { it[Keys.PANEL_BLUR] = level.coerceIn(0f, 10f) }
    }

    suspend fun setPanelTransparency(percent: Float) {
        context.userPreferencesDataStore.edit { it[Keys.PANEL_TRANSPARENCY] = percent.coerceIn(0f, 80f) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.userPreferencesDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setViewPreset(preset: ViewPreset) {
        context.userPreferencesDataStore.edit { it[Keys.VIEW_PRESET] = preset.name }
    }

    suspend fun setSort(option: SortOption, direction: SortDirection) {
        context.userPreferencesDataStore.edit {
            it[Keys.SORT_OPTION] = option.name
            it[Keys.SORT_DIRECTION] = direction.name
        }
    }

    suspend fun setShowHiddenFiles(show: Boolean) {
        context.userPreferencesDataStore.edit { it[Keys.SHOW_HIDDEN] = show }
    }

    suspend fun setAtmosphericBackground(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[Keys.ATMOSPHERIC_BG] = enabled }
    }

    suspend fun setBackgroundBlurDp(blurDp: Float) {
        context.userPreferencesDataStore.edit {
            it[Keys.BACKGROUND_BLUR_DP] = blurDp.coerceIn(0f, 10f)
        }
    }

    suspend fun setVideoAutoPlayNext(enabled: Boolean) {
        context.userPreferencesDataStore.edit {
            it[Keys.VIDEO_AUTO_PLAY_NEXT] = enabled
        }
    }

    suspend fun setImageCacheLimitMb(limitMb: Int) {
        val normalized = withContext(Dispatchers.IO) {
            ImageCacheManager.applyLimitMb(context, limitMb)
        }
        context.userPreferencesDataStore.edit {
            it[Keys.IMAGE_CACHE_LIMIT_MB] = normalized
        }
    }

    suspend fun setFolderColor(preset: FolderColorPreset) {
        context.userPreferencesDataStore.edit { it[Keys.FOLDER_COLOR] = preset.name }
    }

    fun getEditableWallpaperFile(currentWallpaperPath: String?): File? {
        val sourceFile = File(File(context.filesDir, "wallpapers"), WALLPAPER_SOURCE_FILE)
        if (sourceFile.exists() && sourceFile.length() > 0L) return sourceFile
        return currentWallpaperPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    }

    suspend fun saveOptimizedWallpaper(
        sourceBitmap: Bitmap,
        frameAspect: Float,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float,
        persistAsSource: Boolean
    ): Result<WallpaperSaveResult> = withContext(Dispatchers.IO) {
        runCatching {
            val wallpaperDir = File(context.filesDir, "wallpapers").apply { mkdirs() }
            val sourceCopy = File(wallpaperDir, WALLPAPER_SOURCE_FILE)
            if (persistAsSource || !sourceCopy.exists()) {
                WallpaperImageOptimizer.writeJpeg(
                    bitmap = sourceBitmap,
                    destFile = sourceCopy,
                    quality = 88
                )
            }

            // Delete old cropped bg_*.jpg outputs while keeping wallpaper_source.jpg intact
            wallpaperDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("bg_") && file.name.endsWith(".jpg")) {
                    file.delete()
                }
            }

            val cropped = WallpaperImageOptimizer.cropAndOptimizeBitmap(
                source = sourceBitmap,
                frameAspect = frameAspect,
                zoom = zoom,
                panXFraction = panXFraction,
                panYFraction = panYFraction,
                maxWidth = WallpaperImageOptimizer.DEFAULT_MAX_WIDTH,
                maxHeight = WallpaperImageOptimizer.DEFAULT_MAX_HEIGHT
            )
            val outFile = File(wallpaperDir, "bg_${System.currentTimeMillis()}.jpg")
            try {
                WallpaperImageOptimizer.writeJpeg(
                    bitmap = cropped,
                    destFile = outFile,
                    quality = WallpaperImageOptimizer.DEFAULT_JPEG_QUALITY
                )
                context.userPreferencesDataStore.edit {
                    it[Keys.CUSTOM_WALLPAPER_PATH] = outFile.absolutePath
                }
                WallpaperSaveResult(
                    savedPath = outFile.absolutePath,
                    width = cropped.width,
                    height = cropped.height,
                    fileSizeBytes = outFile.length()
                )
            } finally {
                if (cropped !== sourceBitmap && !cropped.isRecycled) {
                    cropped.recycle()
                }
            }
        }
    }

    suspend fun saveCustomWallpaper(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val source = WallpaperImageOptimizer.decodeSourceBitmap(
                context = context,
                uri = uri,
                maxDim = WallpaperImageOptimizer.SOURCE_MAX_DIMENSION
            ) ?: throw IllegalStateException("Không thể đọc hình ảnh đã chọn.")
            try {
                val res = saveOptimizedWallpaper(
                    sourceBitmap = source,
                    frameAspect = 9f / 19.5f,
                    zoom = 1f,
                    panXFraction = 0f,
                    panYFraction = 0f,
                    persistAsSource = true
                ).getOrThrow()
                res.savedPath
            } finally {
                if (!source.isRecycled) source.recycle()
            }
        }
    }

    suspend fun clearCustomWallpaper() = withContext(Dispatchers.IO) {
        val wallpaperDir = File(context.filesDir, "wallpapers")
        wallpaperDir.listFiles()?.forEach { it.delete() }
        context.userPreferencesDataStore.edit {
            it.remove(Keys.CUSTOM_WALLPAPER_PATH)
        }
    }

    companion object {
        private const val WALLPAPER_SOURCE_FILE = "wallpaper_source.jpg"
    }

    suspend fun toggleFavorite(path: String): Boolean {
        var isNowFavorite = false
        context.userPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_PATHS]?.toMutableSet() ?: mutableSetOf()
            if (current.contains(path)) {
                current.remove(path)
                isNowFavorite = false
            } else {
                current.add(path)
                isNowFavorite = true
            }
            prefs[Keys.FAVORITE_PATHS] = current
        }
        return isNowFavorite
    }

    suspend fun updateFavoritePath(oldPath: String, newPath: String) {
        context.userPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_PATHS]?.toMutableSet() ?: return@edit
            if (current.remove(oldPath)) {
                current.add(newPath)
                prefs[Keys.FAVORITE_PATHS] = current
            }
        }
    }

    suspend fun removeFavorites(paths: Collection<String>) {
        context.userPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_PATHS]?.toMutableSet() ?: return@edit
            current.removeAll(paths.toSet())
            prefs[Keys.FAVORITE_PATHS] = current
        }
    }

    suspend fun recordRecentMediaFolder(folderPath: String) {
        val normalized = folderPath.trim()
        if (normalized.isEmpty()) return
        context.userPreferencesDataStore.edit { prefs ->
            val existing = prefs[Keys.RECENT_MEDIA_FOLDERS]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && it != normalized }
                ?: emptyList()
            val updated = (listOf(normalized) + existing).take(40)
            prefs[Keys.RECENT_MEDIA_FOLDERS] = updated.joinToString("\n")
        }
    }

    suspend fun recordRecentFile(filePath: String) {
        val normalized = filePath.trim()
        if (normalized.isEmpty()) return
        context.userPreferencesDataStore.edit { prefs ->
            val existing = prefs[Keys.RECENT_FILES]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && it != normalized }
                ?: emptyList()
            val updated = (listOf(normalized) + existing).take(24)
            prefs[Keys.RECENT_FILES] = updated.joinToString("\n")
        }
    }

    suspend fun updateRecentFilePath(oldPath: String, newPath: String) {
        context.userPreferencesDataStore.edit { prefs ->
            val existing = prefs[Keys.RECENT_FILES]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: return@edit
            if (oldPath !in existing) return@edit
            val updated = existing.map { if (it == oldPath) newPath else it }.distinct()
            prefs[Keys.RECENT_FILES] = updated.joinToString("\n")
        }
    }

    suspend fun removeRecentFiles(paths: Collection<String>) {
        val toRemove = paths.toSet()
        if (toRemove.isEmpty()) return
        context.userPreferencesDataStore.edit { prefs ->
            val existing = prefs[Keys.RECENT_FILES]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && it !in toRemove }
                ?: return@edit
            prefs[Keys.RECENT_FILES] = existing.joinToString("\n")
        }
    }

    suspend fun clearRecentFiles() {
        context.userPreferencesDataStore.edit { prefs ->
            prefs.remove(Keys.RECENT_FILES)
            prefs[Keys.RECENT_HISTORY_CLEARED] = true
        }
    }

    suspend fun setVaultPinHash(pinHash: String?) {
        context.userPreferencesDataStore.edit { prefs ->
            if (pinHash.isNullOrBlank()) {
                prefs.remove(Keys.VAULT_PIN_HASH)
                prefs[Keys.VAULT_BIOMETRIC_ENABLED] = false
            } else {
                prefs[Keys.VAULT_PIN_HASH] = pinHash
            }
        }
    }

    suspend fun setVaultBiometricEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.VAULT_BIOMETRIC_ENABLED] = enabled
        }
    }

    val savedPlaylistsFlow: Flow<List<SavedAudioPlaylist>> = context.userPreferencesDataStore.data.map { prefs ->
        decodePlaylists(prefs[Keys.SAVED_AUDIO_PLAYLISTS])
    }

    suspend fun saveAudioPlaylist(playlist: SavedAudioPlaylist) {
        context.userPreferencesDataStore.edit { prefs ->
            val current = decodePlaylists(prefs[Keys.SAVED_AUDIO_PLAYLISTS]).toMutableList()
            val idx = current.indexOfFirst { it.id == playlist.id }
            if (idx >= 0) {
                current[idx] = playlist
            } else {
                current.add(playlist)
            }
            prefs[Keys.SAVED_AUDIO_PLAYLISTS] = encodePlaylists(current)
        }
    }

    suspend fun deleteAudioPlaylist(playlistId: String) {
        context.userPreferencesDataStore.edit { prefs ->
            val updated = decodePlaylists(prefs[Keys.SAVED_AUDIO_PLAYLISTS]).filterNot { it.id == playlistId }
            prefs[Keys.SAVED_AUDIO_PLAYLISTS] = encodePlaylists(updated)
        }
    }

    suspend fun addTracksToAudioPlaylist(playlistId: String, trackPaths: List<String>) {
        if (trackPaths.isEmpty()) return
        context.userPreferencesDataStore.edit { prefs ->
            val current = decodePlaylists(prefs[Keys.SAVED_AUDIO_PLAYLISTS]).toMutableList()
            val idx = current.indexOfFirst { it.id == playlistId }
            if (idx >= 0) {
                val existing = current[idx]
                val merged = (existing.trackPaths + trackPaths).distinct()
                current[idx] = existing.copy(trackPaths = merged)
                prefs[Keys.SAVED_AUDIO_PLAYLISTS] = encodePlaylists(current)
            }
        }
    }

    suspend fun removeTrackFromAudioPlaylist(playlistId: String, trackPath: String) {
        context.userPreferencesDataStore.edit { prefs ->
            val current = decodePlaylists(prefs[Keys.SAVED_AUDIO_PLAYLISTS]).toMutableList()
            val idx = current.indexOfFirst { it.id == playlistId }
            if (idx >= 0) {
                val existing = current[idx]
                current[idx] = existing.copy(trackPaths = existing.trackPaths.filterNot { it == trackPath })
                prefs[Keys.SAVED_AUDIO_PLAYLISTS] = encodePlaylists(current)
            }
        }
    }

    private fun decodePlaylists(rawJson: String?): List<SavedAudioPlaylist> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val pathsArr = obj.optJSONArray("paths") ?: JSONArray()
                    val paths = buildList {
                        for (j in 0 until pathsArr.length()) {
                            pathsArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    add(SavedAudioPlaylist(id = id, name = name, trackPaths = paths))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodePlaylists(playlists: List<SavedAudioPlaylist>): String {
        val arr = JSONArray()
        playlists.forEach { playlist ->
            val pathsArr = JSONArray()
            playlist.trackPaths.forEach { pathsArr.put(it) }
            val obj = JSONObject()
                .put("id", playlist.id)
                .put("name", playlist.name)
                .put("paths", pathsArr)
            arr.put(obj)
        }
        return arr.toString()
    }

    val videoPositionsFlow: Flow<Map<String, Int>> = context.userPreferencesDataStore.data.map { prefs ->
        decodeVideoPositions(prefs[Keys.VIDEO_POSITIONS])
    }

    suspend fun saveVideoPosition(path: String, positionMs: Int) {
        if (path.isBlank()) return
        context.userPreferencesDataStore.edit { prefs ->
            val current = LinkedHashMap(decodeVideoPositions(prefs[Keys.VIDEO_POSITIONS]))
            current.remove(path)
            if (positionMs >= 3000) {
                current[path] = positionMs
            }
            while (current.size > 100) {
                val oldestKey = current.keys.firstOrNull() ?: break
                current.remove(oldestKey)
            }
            val obj = JSONObject()
            current.forEach { (k, v) -> obj.put(k, v) }
            prefs[Keys.VIDEO_POSITIONS] = obj.toString()
        }
    }

    private fun decodeVideoPositions(rawJson: String?): Map<String, Int> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(rawJson)
            val result = LinkedHashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optInt(key, 0)
                if (value >= 3000) result[key] = value
            }
            result
        }.getOrDefault(emptyMap())
    }

    val viewOnPcSettingsFlow: Flow<ViewOnPcSettings> = context.userPreferencesDataStore.data.map { prefs ->
        decodeViewOnPcSettings(prefs[Keys.VIEW_ON_PC_SETTINGS])
    }

    suspend fun saveViewOnPcSettings(settings: ViewOnPcSettings) {
        context.userPreferencesDataStore.edit { prefs ->
            val obj = JSONObject()
                .put("closeOnExit", settings.closeOnExit)
                .put("port", settings.sanitizedPort)
                .put("rootPath", settings.rootPath)
                .put("anonymousAllowed", settings.anonymousAllowed)
                .put("username", settings.username)
                .put("passwordHash", settings.passwordHash ?: "")
                .put("charsetName", settings.charsetName)
                .put("enableWebBrowserAccess", settings.enableWebBrowserAccess)
            prefs[Keys.VIEW_ON_PC_SETTINGS] = obj.toString()
        }
    }

    private fun decodeViewOnPcSettings(rawJson: String?): ViewOnPcSettings {
        if (rawJson.isNullOrBlank()) return ViewOnPcSettings()
        return runCatching {
            val obj = JSONObject(rawJson)
            ViewOnPcSettings(
                closeOnExit = obj.optBoolean("closeOnExit", true),
                port = obj.optInt("port", 8304).coerceIn(1025, 65534),
                rootPath = obj.optString("rootPath", ""),
                anonymousAllowed = obj.optBoolean("anonymousAllowed", true),
                username = obj.optString("username", "profiles").ifBlank { "profiles" },
                passwordHash = obj.optString("passwordHash", "").takeIf { it.isNotBlank() },
                charsetName = obj.optString("charsetName", "UTF-8").ifBlank { "UTF-8" },
                enableWebBrowserAccess = obj.optBoolean("enableWebBrowserAccess", true)
            )
        }.getOrDefault(ViewOnPcSettings())
    }
}
