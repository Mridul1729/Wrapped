package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.phasesDataStore by preferencesDataStore(name = "phases_preferences")

data class TrackingPreferences(
    val autoFetchArtwork: Boolean = true,
    val userAllowedPackages: Set<String> = emptySet(),
    val userBlockedPackages: Set<String> = emptySet(),
    val seenMediaPackages: Set<String> = emptySet(),
)

class ThemePreferencesRepository(private val context: Context) {
    private val darkMoonKey = booleanPreferencesKey("is_dark_moon_theme")
    private val autoFetchArtworkKey = booleanPreferencesKey("auto_fetch_artwork")
    private val allowedPackagesKey = stringSetPreferencesKey("allowed_media_packages")
    private val blockedPackagesKey = stringSetPreferencesKey("blocked_media_packages")
    private val seenPackagesKey = stringSetPreferencesKey("seen_media_packages")

    val isDarkMoonTheme: Flow<Boolean> = context.phasesDataStore.data.map { prefs ->
        prefs[darkMoonKey] ?: true
    }

    val trackingPreferences: Flow<TrackingPreferences> = context.phasesDataStore.data.map { prefs ->
        TrackingPreferences(
            autoFetchArtwork = prefs[autoFetchArtworkKey] ?: true,
            userAllowedPackages = prefs[allowedPackagesKey] ?: emptySet(),
            userBlockedPackages = prefs[blockedPackagesKey] ?: emptySet(),
            seenMediaPackages = prefs[seenPackagesKey] ?: emptySet(),
        )
    }

    suspend fun getTrackingPreferencesSnapshot(): TrackingPreferences {
        return trackingPreferences.first()
    }

    suspend fun setDarkMoonTheme(isDark: Boolean) {
        context.phasesDataStore.edit { prefs ->
            prefs[darkMoonKey] = isDark
        }
    }

    suspend fun setAutoFetchArtwork(enabled: Boolean) {
        context.phasesDataStore.edit { prefs ->
            prefs[autoFetchArtworkKey] = enabled
        }
    }

    suspend fun recordSeenMediaPackage(packageName: String) {
        if (packageName.isBlank()) return
        context.phasesDataStore.edit { prefs ->
            val current = prefs[seenPackagesKey] ?: emptySet()
            if (packageName !in current) {
                prefs[seenPackagesKey] = (current + packageName).take(24).toSet()
            }
        }
    }

    suspend fun setPackageTrackingAllowed(packageName: String, allowed: Boolean) {
        if (packageName.isBlank()) return
        context.phasesDataStore.edit { prefs ->
            val allowedSet = (prefs[allowedPackagesKey] ?: emptySet()).toMutableSet()
            val blockedSet = (prefs[blockedPackagesKey] ?: emptySet()).toMutableSet()
            if (allowed) {
                blockedSet.remove(packageName)
                allowedSet.add(packageName)
            } else {
                allowedSet.remove(packageName)
                blockedSet.add(packageName)
            }
            prefs[allowedPackagesKey] = allowedSet
            prefs[blockedPackagesKey] = blockedSet
        }
    }
}
