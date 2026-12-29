package ru.mygrafik.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import ru.mygrafik.app.domain.ShiftTime
import java.io.IOException

private val Context.settings by preferencesDataStore("settings")

enum class ThemeMode(val id: String) {
    Light("light"), Graphite("graphite"), Amoled("amoled")
}

data class DefaultRates(
    val rate: Long = 50_000L,
    val mentorRate: Long? = null,
    val mentorEnabled: Boolean = false,
) {
    init {
        require(rate in 0..ShiftTime.MAX_RATE_KOPECKS) { "Некорректная ставка" }
        require(mentorRate == null || mentorRate in 1..ShiftTime.MAX_RATE_KOPECKS) {
            "Ставка наставника должна быть от 0,01 до 10 000 000 ₽/ч"
        }
        require(!mentorEnabled || mentorRate == null || mentorRate > rate) {
            "Ставка наставника должна быть выше обычной"
        }
    }
}

class SettingsRepository(private val context: Context) {
    private val rateKey = longPreferencesKey("default_rate_kopecks")
    private val mentorRateKey = longPreferencesKey("default_mentor_rate_kopecks")
    private val mentorEnabledKey = booleanPreferencesKey("mentor_enabled")
    private val amoledKey = booleanPreferencesKey("amoled_theme")
    private val themeKey = stringPreferencesKey("theme")
    val theme = context.settings.data.map { preferences ->
        ThemeMode.entries.find { it.id == preferences[themeKey] }
            ?: if (preferences[amoledKey] == true) ThemeMode.Amoled else ThemeMode.Graphite
    }.catch { if (it is IOException) emit(ThemeMode.Graphite) else throw it }
    val amoled = theme.map { it == ThemeMode.Amoled }
    val defaultRates = context.settings.data
        .map { DefaultRates(it[rateKey] ?: 50_000L, it[mentorRateKey], it[mentorEnabledKey] ?: false) }
        .catch { if (it is IOException) emit(DefaultRates()) else throw it }
    suspend fun setDefaultRates(rates: DefaultRates) {
        context.settings.edit {
            it[rateKey] = rates.rate
            it[mentorEnabledKey] = rates.mentorEnabled
            if (rates.mentorRate == null) it.remove(mentorRateKey) else it[mentorRateKey] = rates.mentorRate
        }
    }
    suspend fun setTheme(mode: ThemeMode) {
        context.settings.edit {
            it[themeKey] = mode.id
            it.remove(amoledKey)
        }
    }
    suspend fun setAmoled(enabled: Boolean) = setTheme(if (enabled) ThemeMode.Amoled else ThemeMode.Graphite)
}
