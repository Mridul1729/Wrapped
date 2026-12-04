package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.phasesDataStore by preferencesDataStore(name = "phases_preferences")

class ThemePreferencesRepository(private val context: Context) {
    private val darkMoonKey = booleanPreferencesKey("is_dark_moon_theme")

    val isDarkMoonTheme: Flow<Boolean> = context.phasesDataStore.data.map { prefs ->
        prefs[darkMoonKey] ?: true
    }

    suspend fun setDarkMoonTheme(isDark: Boolean) {
        context.phasesDataStore.edit { prefs ->
            prefs[darkMoonKey] = isDark
        }
    }
}
