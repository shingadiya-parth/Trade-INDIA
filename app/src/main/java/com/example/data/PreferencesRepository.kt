package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.terminalDataStore: DataStore<Preferences> by preferencesDataStore(name = "trade_intelligence_prefs")

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val REGION_LEFT = floatPreferencesKey("region_left")
        val REGION_TOP = floatPreferencesKey("region_top")
        val REGION_RIGHT = floatPreferencesKey("region_right")
        val REGION_BOTTOM = floatPreferencesKey("region_bottom")
        val BATTERY_SAVER_SCAN = booleanPreferencesKey("battery_saver_scan")
        val SCAN_INTERVAL_MS = intPreferencesKey("scan_interval_ms")
        val VOICE_LANG = stringPreferencesKey("voice_lang")
        val LOCAL_ONLY_PRIVACY = booleanPreferencesKey("local_only_privacy")
    }

    val onboardingCompleted: Flow<Boolean> = context.terminalDataStore.data.map {
        it[Keys.ONBOARDING_COMPLETED] ?: false
    }

    val chartRegion: Flow<ChartRegionRect> = context.terminalDataStore.data.map {
        ChartRegionRect(
            leftPct = it[Keys.REGION_LEFT] ?: 0.06f,
            topPct = it[Keys.REGION_TOP] ?: 0.16f,
            rightPct = it[Keys.REGION_RIGHT] ?: 0.92f,
            bottomPct = it[Keys.REGION_BOTTOM] ?: 0.78f,
        )
    }

    val batterySaverScan: Flow<Boolean> = context.terminalDataStore.data.map {
        it[Keys.BATTERY_SAVER_SCAN] ?: true
    }

    val scanIntervalMs: Flow<Int> = context.terminalDataStore.data.map {
        it[Keys.SCAN_INTERVAL_MS] ?: 2000
    }

    val localOnlyPrivacy: Flow<Boolean> = context.terminalDataStore.data.map {
        it[Keys.LOCAL_ONLY_PRIVACY] ?: true
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.terminalDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun saveChartRegion(rect: ChartRegionRect) {
        context.terminalDataStore.edit {
            it[Keys.REGION_LEFT] = rect.leftPct.coerceIn(0f, 0.8f)
            it[Keys.REGION_TOP] = rect.topPct.coerceIn(0f, 0.8f)
            it[Keys.REGION_RIGHT] = rect.rightPct.coerceIn(0.2f, 1f)
            it[Keys.REGION_BOTTOM] = rect.bottomPct.coerceIn(0.2f, 1f)
        }
    }

    suspend fun setBatterySaverScan(enabled: Boolean) {
        context.terminalDataStore.edit { it[Keys.BATTERY_SAVER_SCAN] = enabled }
    }

    suspend fun setScanIntervalMs(intervalMs: Int) {
        context.terminalDataStore.edit { it[Keys.SCAN_INTERVAL_MS] = intervalMs.coerceIn(1000, 10000) }
    }

    suspend fun setLocalOnlyPrivacy(enabled: Boolean) {
        context.terminalDataStore.edit { it[Keys.LOCAL_ONLY_PRIVACY] = enabled }
    }

    suspend fun setVoiceLanguage(code: String) {
        context.terminalDataStore.edit { it[Keys.VOICE_LANG] = code }
    }
}
