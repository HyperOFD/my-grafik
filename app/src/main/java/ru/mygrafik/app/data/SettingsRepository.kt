package ru.mygrafik.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settings by preferencesDataStore("settings")

class SettingsRepository(private val context: Context) {
    private val rateKey = longPreferencesKey("default_rate_kopecks")
    private val amoledKey = booleanPreferencesKey("amoled_theme")
    val amoled = context.settings.data
        .map { it[amoledKey] ?: false }
        .catch { if (it is IOException) emit(false) else throw it }
    val defaultRate = context.settings.data
        .map { it[rateKey] ?: 50_000L }
        .catch { if (it is IOException) emit(50_000L) else throw it }
    suspend fun setDefaultRate(rate: Long) { context.settings.edit { it[rateKey] = rate } }
    suspend fun setAmoled(enabled: Boolean) { context.settings.edit { it[amoledKey] = enabled } }
}
