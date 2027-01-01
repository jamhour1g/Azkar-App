package com.azkar.background

import androidx.datastore.preferences.core.booleanPreferencesKey
import com.azkar.settings.SettingsStore
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class BackgroundPreference(
    private val settings: SettingsStore,
) {
    private val key = booleanPreferencesKey("desktop.memorySaver")
    val enabled = settings.changes.map { it[key] == true }.distinctUntilChanged()

    suspend fun setEnabled(enabled: Boolean): Boolean {
        settings.edit { this[key] = enabled }
        return settings.read(key) == enabled
    }
}
