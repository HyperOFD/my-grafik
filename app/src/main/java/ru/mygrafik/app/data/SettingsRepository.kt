package ru.mygrafik.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settings by preferencesDataStore("settings")

enum class ThemeMode(val id: String) {
    Light("light"), Graphite("graphite"), Amoled("amoled")
}

class SettingsRepository(private val context: Context) {
    private val rateKey = longPreferencesKey("default_rate_kopecks")
    private val amoledKey = booleanPreferencesKey("amoled_theme")
    private val themeKey = stringPreferencesKey("theme")
    val theme = context.settings.data.map { preferences ->
        ThemeMode.entries.find { it.id == preferences[themeKey] }
            ?: if (preferences[amoledKey] == true) ThemeMode.Amoled else ThemeMode.Graphite
    }.catch { if (it is IOException) emit(ThemeMode.Graphite) else throw it }
    val amoled = theme.map { it == ThemeMode.Amoled }
    val defaultRate = context.settings.data
        .map { it[rateKey] ?: 50_000L }
        .catch { if (it is IOException) emit(50_000L) else throw it }
    suspend fun setDefaultRate(rate: Long) { context.settings.edit { it[rateKey] = rate } }
    suspend fun setTheme(mode: ThemeMode) {
        context.settings.edit {
            it[themeKey] = mode.id
            it.remove(amoledKey)
        }
    }
    suspend fun setAmoled(enabled: Boolean) = setTheme(if (enabled) ThemeMode.Amoled else ThemeMode.Graphite)
}
