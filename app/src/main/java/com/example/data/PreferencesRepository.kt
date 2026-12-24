package com.example.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.FolderColorPreset
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.model.ViewPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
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
        val BACKGROUND_BLUR_DP = floatPreferencesKey("background_blur_dp")
        val FOLDER_COLOR = stringPreferencesKey("folder_color")
        val FAVORITE_PATHS = stringSetPreferencesKey("favorite_paths")
        val RECENT_MEDIA_FOLDERS = stringPreferencesKey("recent_media_folders")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_BIOMETRIC_ENABLED = booleanPreferencesKey("vault_biometric_enabled")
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
            backgroundBlurDp = (prefs[Keys.BACKGROUND_BLUR_DP] ?: 8f).coerceIn(0f, 24f),
            folderColor = prefs[Keys.FOLDER_COLOR]?.let { runCatching { FolderColorPreset.valueOf(it) }.getOrNull() }
                ?: FolderColorPreset.GREEN,
            favoritePaths = prefs[Keys.FAVORITE_PATHS] ?: emptySet(),
            recentMediaFolderPaths = prefs[Keys.RECENT_MEDIA_FOLDERS]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList(),
            vaultPinHash = prefs[Keys.VAULT_PIN_HASH]?.takeIf { it.isNotBlank() },
            vaultBiometricEnabled = prefs[Keys.VAULT_BIOMETRIC_ENABLED] ?: false
        )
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
            it[Keys.BACKGROUND_BLUR_DP] = blurDp.coerceIn(0f, 24f)
        }
    }

    suspend fun setFolderColor(preset: FolderColorPreset) {
        context.userPreferencesDataStore.edit { it[Keys.FOLDER_COLOR] = preset.name }
    }

    suspend fun saveCustomWallpaper(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val wallpaperDir = File(context.filesDir, "wallpapers").apply { mkdirs() }
            // Delete previous wallpaper files so cache stays clean and Coil always loads the new file
            wallpaperDir.listFiles()?.forEach { it.delete() }
            val outFile = File(wallpaperDir, "bg_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Không thể đọc hình ảnh đã chọn.")

            context.userPreferencesDataStore.edit {
                it[Keys.CUSTOM_WALLPAPER_PATH] = outFile.absolutePath
            }
            outFile.absolutePath
        }
    }

    suspend fun clearCustomWallpaper() = withContext(Dispatchers.IO) {
        val wallpaperDir = File(context.filesDir, "wallpapers")
        wallpaperDir.listFiles()?.forEach { it.delete() }
        context.userPreferencesDataStore.edit {
            it.remove(Keys.CUSTOM_WALLPAPER_PATH)
        }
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
}
