package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.model.ViewPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
        val FAVORITE_PATHS = stringSetPreferencesKey("favorite_paths")
    }

    val preferencesFlow: Flow<UserPreferences> = context.userPreferencesDataStore.data.map { prefs ->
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
            favoritePaths = prefs[Keys.FAVORITE_PATHS] ?: emptySet()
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
}
